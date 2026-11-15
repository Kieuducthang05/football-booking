package com.footballbooking.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.oauth2.jwt.Jwt;

class AccessTokenLifetimeValidatorTests {
	static Stream<Arguments> lifetimes() {
		Instant at = Instant.parse("2026-11-15T08:00:00Z");
		return Stream.of(Arguments.of(null, null, false), Arguments.of(at, null, false),
				Arguments.of(null, at, false), Arguments.of(at, at, false),
				Arguments.of(at, at.minusSeconds(1), false), Arguments.of(at, at.plusSeconds(1), true));
	}

	@ParameterizedTest @MethodSource("lifetimes")
	void requiresBothTimestampsAndPositiveLifetime(Instant issued, Instant expires, boolean valid) {
		Jwt jwt = mock(Jwt.class);
		when(jwt.getIssuedAt()).thenReturn(issued);
		when(jwt.getExpiresAt()).thenReturn(expires);
		var result = new AccessTokenLifetimeValidator().validate(jwt);
		assertThat(result.hasErrors()).isEqualTo(!valid);
		if (!valid) assertThat(result.getErrors()).extracting("errorCode").containsExactly("invalid_token");
	}
}
