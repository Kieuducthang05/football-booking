package com.footballbooking.config.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOrigins) {

	public CorsProperties {
		if (allowedOrigins == null || allowedOrigins.isEmpty()) {
			throw new IllegalStateException("At least one CORS allowed origin must be configured");
		}
		allowedOrigins = allowedOrigins.stream()
				.map(origin -> origin == null ? "" : origin.trim())
				.toList();
		if (allowedOrigins.stream().anyMatch(String::isBlank)) {
			throw new IllegalStateException("CORS allowed origins must not be blank");
		}
		if (allowedOrigins.contains("*")) {
			throw new IllegalStateException("Wildcard CORS origins are not allowed");
		}
		if (allowedOrigins.stream().anyMatch(origin -> !origin.startsWith("http://")
				&& !origin.startsWith("https://"))) {
			throw new IllegalStateException("CORS allowed origins must use HTTP or HTTPS");
		}
	}
}
