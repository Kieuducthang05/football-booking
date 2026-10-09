package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.footballbooking.auth.api.LoginRequest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.auth.infrastructure.UserIdentityRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.infrastructure.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTests {

	@Mock
	private UserRepository userRepository;
	@Mock
	private RefreshTokenRepository refreshTokenRepository;
	@Mock
	private UserIdentityRepository userIdentityRepository;
	@Mock
	private PasswordEncoder passwordEncoder;
	@Mock
	private TokenService tokenService;
	@Mock
	private CredentialNormalizer normalizer;
	@Mock
	private CurrentUserProvider currentUserProvider;

	private AuthService authService;

	@BeforeEach
	void setUp() {
		when(passwordEncoder.encode(org.mockito.ArgumentMatchers.anyString()))
				.thenReturn("$2a$10$dummy-hash-for-timing-protection");
		authService = new AuthService(
				userRepository,
				refreshTokenRepository,
				userIdentityRepository,
				passwordEncoder,
				tokenService,
				normalizer,
				currentUserProvider);
	}

	@Test
	void unknownAccountStillChecksDummyHashAndReturnsGenericError() {
		when(normalizer.email(" Missing@Example.com ")).thenReturn("missing@example.com");
		when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

		BusinessException exception = catchThrowableOfType(
				() -> authService.login(
						new LoginRequest(" Missing@Example.com ", "wrong-password"),
						new ClientMetadata("127.0.0.1", "unit-test")),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("INVALID_CREDENTIALS");
		verify(passwordEncoder).matches(
				"wrong-password",
				"$2a$10$dummy-hash-for-timing-protection");
		verifyNoInteractions(tokenService, refreshTokenRepository, currentUserProvider);
	}

	@ParameterizedTest
	@ValueSource(strings = {"active", "replaced", "revoked", "expired"})
	void logoutRevokesTheRefreshFamilyRegardlessOfPresentedTokenState(String state) {
		var now = java.time.Instant.parse("2026-10-09T00:00:00Z");
		var user = com.footballbooking.user.domain.User.createCustomer("user@example.test", null, "hash", "User");
		var family = java.util.UUID.randomUUID();
		var token = new com.footballbooking.auth.domain.RefreshToken(user, "hash", family,
				state.equals("expired") ? now.minusSeconds(1) : now.plusSeconds(900), null, null);
		if (state.equals("revoked")) token.revoke(now.minusSeconds(10));
		if (state.equals("replaced")) token.replaceWith(
				new com.footballbooking.auth.domain.RefreshToken(user, "next-hash", family,
						now.plusSeconds(1800), null, null), now.minusSeconds(10));
		when(tokenService.hashRefreshToken("raw")).thenReturn("hash");
		when(tokenService.now()).thenReturn(now);
		when(refreshTokenRepository.findByTokenHashForUpdate("hash")).thenReturn(Optional.of(token));

		authService.logout("raw");

		verify(refreshTokenRepository).revokeFamily(family, now);
		verify(refreshTokenRepository).findByTokenHashForUpdate("hash");
		org.mockito.Mockito.verifyNoMoreInteractions(refreshTokenRepository);
		verifyNoInteractions(userRepository, currentUserProvider);
		assertThat(user.getAuthVersion()).isZero();
	}

	@Test
	void logoutWithUnknownTokenIsANoOp() {
		when(tokenService.hashRefreshToken("unknown")).thenReturn("missing-hash");
		when(refreshTokenRepository.findByTokenHashForUpdate("missing-hash")).thenReturn(Optional.empty());
		authService.logout("unknown");
		verify(refreshTokenRepository).findByTokenHashForUpdate("missing-hash");
		org.mockito.Mockito.verifyNoMoreInteractions(refreshTokenRepository);
		verifyNoInteractions(userRepository, currentUserProvider);
	}

	@ParameterizedTest
	@ValueSource(strings = {"password", "block", "role"})
	void previousRefreshTokenCannotCreateNewSessionAfterSecurityChange(String change) {
		var now = java.time.Instant.now();
		var user = com.footballbooking.user.domain.User.createCustomer("user@example.test", null, "hash", "User");
		var token = new com.footballbooking.auth.domain.RefreshToken(user, "hash", java.util.UUID.randomUUID(),
				now.plusSeconds(900), null, null);
		switch (change) {
			case "password" -> user.changePassword("new-hash");
			case "block" -> { user.block(); user.activate(); }
			case "role" -> user.changeRole(com.footballbooking.user.domain.UserRole.OWNER);
		}
		when(tokenService.hashRefreshToken("raw")).thenReturn("hash");
		when(tokenService.now()).thenReturn(now);
		when(refreshTokenRepository.findByTokenHashForUpdate("hash")).thenReturn(Optional.of(token));
		org.assertj.core.api.Assertions.assertThatThrownBy(
				() -> authService.refresh("raw", new ClientMetadata(null, null)))
				.isInstanceOf(InvalidRefreshTokenException.class);
		verify(refreshTokenRepository).revokeFamily(token.getFamilyId(), now);
		org.mockito.Mockito.verify(tokenService, org.mockito.Mockito.never()).createRefreshToken();
		org.mockito.Mockito.verify(tokenService, org.mockito.Mockito.never()).createAccessToken(org.mockito.ArgumentMatchers.any());
	}
}
