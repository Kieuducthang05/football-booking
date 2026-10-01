package com.footballbooking.auth.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.auth.cleanup")
public record AuthDataCleanupProperties(
		Duration refreshTokenRetention,
		Duration passwordResetCodeRetention) {

	public AuthDataCleanupProperties {
		requireNonNegative("refresh token", refreshTokenRetention);
		requireNonNegative("password reset code", passwordResetCodeRetention);
	}

	private static void requireNonNegative(String name, Duration retention) {
		if (retention == null || retention.isNegative()) {
			throw new IllegalStateException("Auth cleanup " + name + " retention must not be negative");
		}
	}
}
