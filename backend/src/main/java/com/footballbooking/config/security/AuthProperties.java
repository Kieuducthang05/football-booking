package com.footballbooking.config.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.auth")
public record AuthProperties(
		String jwtSecret,
		String issuer,
		Duration accessTokenTtl,
		Duration refreshTokenTtl,
		String defaultCountryCode,
		Duration passwordResetCodeTtl,
		Duration passwordResetResendInterval,
		int passwordResetMaxAttempts,
		String googleClientId) {
}
