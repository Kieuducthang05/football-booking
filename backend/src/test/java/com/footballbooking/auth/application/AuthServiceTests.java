package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
}
