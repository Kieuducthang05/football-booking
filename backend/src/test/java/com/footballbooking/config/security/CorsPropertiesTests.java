package com.footballbooking.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

class CorsPropertiesTests {

	@Test
	void acceptsExactHttpOriginsAndRejectsWildcard() {
		CorsProperties properties = new CorsProperties(List.of(
				"https://web.example.com",
				"https://admin.example.com"));

		assertThat(properties.allowedOrigins()).containsExactly(
				"https://web.example.com",
				"https://admin.example.com");
		assertThatThrownBy(() -> new CorsProperties(List.of("*")))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Wildcard");
	}
}
