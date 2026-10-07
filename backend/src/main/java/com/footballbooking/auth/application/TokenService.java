package com.footballbooking.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import com.footballbooking.config.security.AuthProperties;
import com.footballbooking.user.domain.User;

@Service
public class TokenService {

	private static final int REFRESH_TOKEN_BYTES = 32;
	private final JwtEncoder jwtEncoder;
	private final AuthProperties properties;
	private final Clock clock;
	private final SecureRandom secureRandom;

	public TokenService(JwtEncoder jwtEncoder, AuthProperties properties, Clock clock, SecureRandom secureRandom) {
		this.jwtEncoder = jwtEncoder;
		this.properties = properties;
		this.clock = clock;
		this.secureRandom = secureRandom;
	}

	public String createAccessToken(User user) {
		Instant now = clock.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(properties.issuer())
				.issuedAt(now)
				.expiresAt(now.plus(properties.accessTokenTtl()))
				.subject(user.getId().toString())
				.id(UUID.randomUUID().toString())
				.claim("role", user.getRole().name())
				.claim("type", "access")
				.claim("auth_version", user.getAuthVersion())
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	public String createRefreshToken() {
		byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
		secureRandom.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	public String hashRefreshToken(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is not available", exception);
		}
	}

	public Instant refreshTokenExpiry() {
		return clock.instant().plus(properties.refreshTokenTtl());
	}

	public Instant now() {
		return clock.instant();
	}

	public long accessTokenExpiresInSeconds() {
		return properties.accessTokenTtl().toSeconds();
	}
}
