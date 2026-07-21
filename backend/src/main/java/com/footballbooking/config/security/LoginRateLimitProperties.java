package com.footballbooking.config.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security.login-rate-limit")
public record LoginRateLimitProperties(
		boolean enabled,
		int maxRequests,
		Duration window) {

	public LoginRateLimitProperties {
		if (maxRequests < 1) {
			throw new IllegalStateException("Login rate limit max requests must be positive");
		}
		if (window == null || window.toMillis() < 1000) {
			throw new IllegalStateException("Login rate limit window must be at least one second");
		}
	}
}
