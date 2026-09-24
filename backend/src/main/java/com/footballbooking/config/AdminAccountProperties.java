package com.footballbooking.config;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.admin")
public record AdminAccountProperties(
		boolean bootstrapEnabled,
		String email,
		String password) {

	public AdminAccountProperties {
		if (bootstrapEnabled) {
			if (email == null || email.isBlank()) {
				throw new IllegalStateException(
						"ADMIN_EMAIL is required when admin bootstrap is enabled");
			}
			if (password == null || password.isBlank()) {
				throw new IllegalStateException(
						"ADMIN_PASSWORD is required when admin bootstrap is enabled");
			}
			if (password.length() < 14) {
				throw new IllegalStateException(
						"Admin bootstrap password must contain at least 14 characters");
			}
			if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
				throw new IllegalStateException(
						"Admin bootstrap password must not exceed 72 UTF-8 bytes");
			}
		}
	}
}
