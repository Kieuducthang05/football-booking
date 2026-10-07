package com.footballbooking.config.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Component
public class DatabaseUserJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final UserRepository userRepository;

	public DatabaseUserJwtAuthenticationConverter(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		Long userId;
		try {
			userId = Long.valueOf(jwt.getSubject());
		}
		catch (NumberFormatException exception) {
			throw new BadCredentialsException("JWT subject is invalid");
		}

		User user = userRepository.findById(userId)
				.filter(User::isActive)
				.orElseThrow(() -> new BadCredentialsException("JWT user is not active"));
		if (!user.getRole().name().equals(jwt.getClaimAsString("role"))) {
			throw new BadCredentialsException("JWT role is stale");
		}
		Object rawVersion = jwt.getClaims().get("auth_version");
		// Pre-migration tokens belong to version zero. Any security change revokes them.
		long tokenVersion = 0;
		if (rawVersion != null) {
			if (!(rawVersion instanceof Number number)) {
				throw new BadCredentialsException("JWT authentication version is invalid");
			}
			try {
				tokenVersion = new java.math.BigDecimal(number.toString()).longValueExact();
			}
			catch (ArithmeticException | NumberFormatException exception) {
				throw new BadCredentialsException("JWT authentication version is invalid");
			}
		}
		if (tokenVersion < 0 || tokenVersion != user.getAuthVersion()) {
			throw new BadCredentialsException("JWT authentication is revoked");
		}

		return new JwtAuthenticationToken(
				jwt,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())),
				user.getId().toString());
	}
}
