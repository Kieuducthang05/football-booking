package com.footballbooking.config.security;

import java.time.Instant;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/** Enforces the lifetime fields written by TokenService; Spring checks wall-clock expiry. */
final class AccessTokenLifetimeValidator implements OAuth2TokenValidator<Jwt> {
	@Override
	public OAuth2TokenValidatorResult validate(Jwt jwt) {
		Instant issued = jwt.getIssuedAt();
		Instant expires = jwt.getExpiresAt();
		if (issued != null && expires != null && expires.isAfter(issued)) {
			return OAuth2TokenValidatorResult.success();
		}
		return OAuth2TokenValidatorResult.failure(new OAuth2Error(
				"invalid_token", "Invalid access token lifetime", null));
	}
}
