package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.footballbooking.auth.api.ForgotPasswordRequest;
import com.footballbooking.auth.api.ResetPasswordRequest;
import com.footballbooking.auth.domain.PasswordResetCode;
import com.footballbooking.auth.infrastructure.PasswordResetCodeRepository;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.config.security.AuthProperties;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTests {

	private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");

	@Mock
	private UserRepository userRepository;
	@Mock
	private PasswordResetCodeRepository codeRepository;
	@Mock
	private RefreshTokenRepository refreshTokenRepository;
	@Mock
	private PasswordResetMailSender mailSender;
	@Mock
	private PasswordEncoder passwordEncoder;
	@Mock
	private CredentialNormalizer normalizer;
	@Mock
	private SecureRandom secureRandom;

	private PasswordResetService service;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(anyString())).thenAnswer(
				invocation -> "hash:" + invocation.getArgument(0, String.class));
		AuthProperties properties = new AuthProperties(
				"12345678901234567890123456789012",
				"test",
				Duration.ofMinutes(15),
				Duration.ofDays(30),
				"+84",
				Duration.ofMinutes(10),
				Duration.ofMinutes(1),
				5,
				"google-client-id");
		service = new PasswordResetService(
				userRepository,
				codeRepository,
				refreshTokenRepository,
				mailSender,
				passwordEncoder,
				normalizer,
				properties,
				Clock.fixed(NOW, ZoneOffset.UTC),
				secureRandom);
	}

	@Test
	void requestCodeSendsAZeroPaddedSixDigitCodeForAnActiveAccount() {
		User user = mock(User.class);
		when(user.getId()).thenReturn(42L);
		when(user.getEmail()).thenReturn("customer@example.com");
		when(user.getFullName()).thenReturn("Customer");
		when(user.isActive()).thenReturn(true);
		when(normalizer.email(" Customer@Example.com ")).thenReturn("customer@example.com");
		when(userRepository.findByEmailForUpdate("customer@example.com")).thenReturn(Optional.of(user));
		when(codeRepository.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(
				"customer@example.com")).thenReturn(Optional.empty());
		when(secureRandom.nextInt(1_000_000)).thenReturn(1234);

		String response = service.requestCode(new ForgotPasswordRequest(" Customer@Example.com "));

		assertThat(response).contains("If an active account exists");
		verify(codeRepository).deleteAllForUser(42L);
		verify(codeRepository).saveAndFlush(any(PasswordResetCode.class));
		verify(mailSender).sendCode(
				"customer@example.com",
				"Customer",
				"001234",
				Duration.ofMinutes(10));
	}

	@Test
	void unknownAccountReturnsTheSameGenericResponseWithoutSendingMail() {
		when(normalizer.email("missing@example.com")).thenReturn("missing@example.com");
		when(userRepository.findByEmailForUpdate("missing@example.com")).thenReturn(Optional.empty());

		String response = service.requestCode(new ForgotPasswordRequest("missing@example.com"));

		assertThat(response).contains("If an active account exists");
		verify(mailSender, times(0)).sendCode(anyString(), anyString(), anyString(), any());
	}

	@Test
	void validCodeChangesPasswordAndRevokesExistingSessions() {
		User user = mock(User.class);
		when(user.getId()).thenReturn(42L);
		when(user.isActive()).thenReturn(true);
		PasswordResetCode resetCode = new PasswordResetCode(
				user,
				"encoded-code",
				NOW.plusSeconds(600),
				5);
		when(normalizer.email("customer@example.com")).thenReturn("customer@example.com");
		when(codeRepository.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(
				"customer@example.com")).thenReturn(Optional.of(resetCode));
		when(passwordEncoder.matches("123456", "encoded-code")).thenReturn(true);

		service.resetPassword(new ResetPasswordRequest(
				"customer@example.com",
				"123456",
				"NewStrongPass123"));

		verify(user).changePassword("hash:NewStrongPass123");
		verify(refreshTokenRepository).revokeAllForUser(42L, NOW);
		assertThat(resetCode.canBeUsed(NOW)).isFalse();
	}

	@Test
	void fiveInvalidAttemptsPermanentlyInvalidateTheCode() {
		User user = mock(User.class);
		when(user.isActive()).thenReturn(true);
		PasswordResetCode resetCode = new PasswordResetCode(
				user,
				"encoded-code",
				NOW.plusSeconds(600),
				5);
		when(normalizer.email("customer@example.com")).thenReturn("customer@example.com");
		when(codeRepository.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc(
				"customer@example.com")).thenReturn(Optional.of(resetCode));
		when(passwordEncoder.matches("000000", "encoded-code")).thenReturn(false);

		for (int attempt = 0; attempt < 5; attempt++) {
			InvalidPasswordResetCodeException exception = catchThrowableOfType(
					() -> service.resetPassword(new ResetPasswordRequest(
							"customer@example.com",
							"000000",
							"NewStrongPass123")),
					InvalidPasswordResetCodeException.class);
			assertThat(exception.getCode()).isEqualTo("PASSWORD_RESET_CODE_INVALID");
		}

		assertThat(resetCode.canBeUsed(NOW)).isFalse();
		verify(codeRepository, times(5)).saveAndFlush(resetCode);
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"password", "block", "role"})
	void codeIssuedBeforeSecurityChangeCannotResetPassword(String change) {
		User user = User.createCustomer("customer@example.com", null, "old-hash", "Customer");
		PasswordResetCode code = new PasswordResetCode(user, "encoded-code", NOW.plusSeconds(600), 5);
		switch (change) {
			case "password" -> user.changePassword("updated-hash");
			case "block" -> { user.block(); user.activate(); }
			case "role" -> user.changeRole(com.footballbooking.user.domain.UserRole.OWNER);
		}
		String passwordBefore = user.getPasswordHash();
		long versionBefore = user.getAuthVersion();
		when(normalizer.email("customer@example.com")).thenReturn("customer@example.com");
		when(codeRepository.findFirstByUserEmailAndUsedAtIsNullOrderByCreatedAtDesc("customer@example.com"))
				.thenReturn(Optional.of(code));
		org.mockito.Mockito.lenient().when(passwordEncoder.matches("123456", "encoded-code")).thenReturn(true);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.resetPassword(
				new ResetPasswordRequest("customer@example.com", "123456", "NewStrongPass123")))
				.isInstanceOf(InvalidPasswordResetCodeException.class);
		assertThat(user.getPasswordHash()).isEqualTo(passwordBefore);
		assertThat(user.getAuthVersion()).isEqualTo(versionBefore);
		org.mockito.Mockito.verify(userRepository).findByEmailForUpdate("customer@example.com");
		org.mockito.Mockito.verifyNoMoreInteractions(userRepository);
		org.mockito.Mockito.verifyNoInteractions(refreshTokenRepository);
	}
}
