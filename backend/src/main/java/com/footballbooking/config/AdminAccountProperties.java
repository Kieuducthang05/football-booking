package com.footballbooking.config;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.admin")
public record AdminAccountProperties(String email, String password) {

	public AdminAccountProperties {
		if (email == null || email.isBlank()) {
			throw new IllegalStateException("Default admin email must not be blank");
		}
		if (password == null || password.isBlank()) {
			throw new IllegalStateException("Default admin password must not be blank");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new IllegalStateException("Default admin password must not exceed 72 UTF-8 bytes");
		}
	}
}
