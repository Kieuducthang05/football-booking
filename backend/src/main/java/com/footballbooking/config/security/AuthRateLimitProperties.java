package com.footballbooking.config.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security.auth-rate-limit")
public record AuthRateLimitProperties(
		boolean enabled,
		int maxTrackedKeys,
		Limit register,
		Limit googleLogin,
		Limit forgotPassword,
		Limit resetPassword,
		Limit refreshToken,
		Limit logout) {

	public AuthRateLimitProperties {
		if (maxTrackedKeys < 1) {
			throw new IllegalStateException("Auth rate limit max tracked keys must be positive");
		}
		requireLimit("register", register);
		requireLimit("google-login", googleLogin);
		requireLimit("forgot-password", forgotPassword);
		requireLimit("reset-password", resetPassword);
		requireLimit("refresh-token", refreshToken);
		requireLimit("logout", logout);
	}

	private static void requireLimit(String name, Limit limit) {
		if (limit == null) {
			throw new IllegalStateException("Auth rate limit " + name + " configuration is required");
		}
	}

	public record Limit(int maxRequests, Duration window) {

		public Limit {
			if (maxRequests < 1) {
				throw new IllegalStateException("Auth rate limit max requests must be positive");
			}
			if (window == null || window.toMillis() < 1000) {
				throw new IllegalStateException("Auth rate limit window must be at least one second");
			}
		}
	}
}
