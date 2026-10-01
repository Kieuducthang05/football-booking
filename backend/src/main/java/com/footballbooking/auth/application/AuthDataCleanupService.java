package com.footballbooking.auth.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.auth.infrastructure.PasswordResetCodeRepository;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;

@Service
public class AuthDataCleanupService {

	private final RefreshTokenRepository refreshTokenRepository;
	private final PasswordResetCodeRepository passwordResetCodeRepository;
	private final AuthDataCleanupProperties properties;
	private final Clock clock;

	public AuthDataCleanupService(
			RefreshTokenRepository refreshTokenRepository,
			PasswordResetCodeRepository passwordResetCodeRepository,
			AuthDataCleanupProperties properties,
			Clock clock) {
		this.refreshTokenRepository = refreshTokenRepository;
		this.passwordResetCodeRepository = passwordResetCodeRepository;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public CleanupResult cleanupExpiredAuthenticationData() {
		Instant now = clock.instant();
		Instant refreshTokenCutoff = now.minus(properties.refreshTokenRetention());
		Instant passwordResetCodeCutoff = now.minus(properties.passwordResetCodeRetention());

		refreshTokenRepository.clearReplacementReferencesToExpiredBefore(refreshTokenCutoff);
		int deletedRefreshTokens = refreshTokenRepository.deleteExpiredBefore(refreshTokenCutoff);
		int deletedPasswordResetCodes = passwordResetCodeRepository.deleteExpiredBefore(passwordResetCodeCutoff);
		return new CleanupResult(deletedRefreshTokens, deletedPasswordResetCodes);
	}

	public record CleanupResult(int refreshTokens, int passwordResetCodes) {
	}
}
