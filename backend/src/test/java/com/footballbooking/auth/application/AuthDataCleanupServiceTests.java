package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.footballbooking.auth.infrastructure.PasswordResetCodeRepository;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;

class AuthDataCleanupServiceTests {

	@Test
	void deletesExpiredAuthenticationDataAfterConfiguredRetention() {
		Instant now = Instant.parse("2026-10-01T00:00:00Z");
		RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
		PasswordResetCodeRepository resetCodes = mock(PasswordResetCodeRepository.class);
		AuthDataCleanupProperties properties = new AuthDataCleanupProperties(
				Duration.ofDays(7), Duration.ofDays(1));
		AuthDataCleanupService service = new AuthDataCleanupService(
				refreshTokens,
				resetCodes,
				properties,
				Clock.fixed(now, ZoneOffset.UTC));
		Instant refreshCutoff = Instant.parse("2026-09-24T00:00:00Z");
		Instant resetCutoff = Instant.parse("2026-09-30T00:00:00Z");
		when(refreshTokens.deleteExpiredBefore(refreshCutoff)).thenReturn(3);
		when(resetCodes.deleteExpiredBefore(resetCutoff)).thenReturn(5);

		AuthDataCleanupService.CleanupResult result = service.cleanupExpiredAuthenticationData();

		assertThat(result.refreshTokens()).isEqualTo(3);
		assertThat(result.passwordResetCodes()).isEqualTo(5);
		InOrder ordered = inOrder(refreshTokens, resetCodes);
		ordered.verify(refreshTokens).clearReplacementReferencesToExpiredBefore(refreshCutoff);
		ordered.verify(refreshTokens).deleteExpiredBefore(refreshCutoff);
		ordered.verify(resetCodes).deleteExpiredBefore(resetCutoff);
	}
}
