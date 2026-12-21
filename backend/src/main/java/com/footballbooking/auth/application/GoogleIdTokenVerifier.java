package com.footballbooking.auth.application;

import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.AuthProperties;

@Component
public class GoogleIdTokenVerifier implements GoogleCredentialVerifier {

	private static final String GOOGLE_JWK_SET_URI = "https://www.googleapis.com/oauth2/v3/certs";
	private static final List<String> GOOGLE_ISSUERS =
			List.of("accounts.google.com", "https://accounts.google.com");

	private final AuthProperties properties;
	private volatile JwtDecoder decoder;

	public GoogleIdTokenVerifier(AuthProperties properties) {
		this.properties = properties;
	}

	@Override
	public GoogleUserProfile verify(String credential) {
		String clientId = properties.googleClientId();
		if (clientId == null || clientId.isBlank()) {
			throw new BusinessException(
					"GOOGLE_LOGIN_NOT_CONFIGURED",
					"Google login is not configured",
					HttpStatus.SERVICE_UNAVAILABLE);
		}

		try {
			Jwt jwt = decoder(clientId.trim()).decode(credential);
			String subject = jwt.getSubject();
			String email = jwt.getClaimAsString("email");
			Object emailVerified = jwt.getClaim("email_verified");
			if (subject == null || subject.isBlank()
					|| email == null || email.isBlank()
					|| !(Boolean.TRUE.equals(emailVerified)
							|| "true".equalsIgnoreCase(String.valueOf(emailVerified)))) {
				throw invalidCredential();
			}

			String name = jwt.getClaimAsString("name");
			String picture = jwt.getClaimAsString("picture");
			String hostedDomain = jwt.getClaimAsString("hd");
			boolean emailAuthoritative = email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")
					|| (hostedDomain != null && !hostedDomain.isBlank());
			return new GoogleUserProfile(subject, email, name, safePictureUrl(picture), emailAuthoritative);
		}
		catch (JwtException exception) {
			throw invalidCredential();
		}
	}

	private JwtDecoder decoder(String clientId) {
		JwtDecoder current = decoder;
		if (current != null) {
			return current;
		}
		synchronized (this) {
			if (decoder == null) {
				NimbusJwtDecoder created = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWK_SET_URI).build();
				created.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
						new JwtTimestampValidator(),
						googleClaimsValidator(clientId)));
				decoder = created;
			}
			return decoder;
		}
	}

	private OAuth2TokenValidator<Jwt> googleClaimsValidator(String clientId) {
		return jwt -> {
			String issuer = jwt.getIssuer() == null ? null : jwt.getIssuer().toString();
			boolean validIssuer = GOOGLE_ISSUERS.contains(issuer);
			boolean validAudience = jwt.getAudience() != null && jwt.getAudience().contains(clientId);
			String authorizedParty = jwt.getClaimAsString("azp");
			boolean validAuthorizedParty =
					authorizedParty == null || authorizedParty.equals(clientId);
			if (validIssuer && validAudience && validAuthorizedParty) {
				return OAuth2TokenValidatorResult.success();
			}
			return OAuth2TokenValidatorResult.failure(new OAuth2Error(
					"invalid_token",
					"Google token claims are invalid",
					null));
		};
	}

	private String safePictureUrl(String picture) {
		if (picture == null || picture.length() > 2048 || !picture.startsWith("https://")) {
			return null;
		}
		return picture;
	}

	private BusinessException invalidCredential() {
		return new BusinessException(
				"GOOGLE_CREDENTIAL_INVALID",
				"Google credential is invalid",
				HttpStatus.UNAUTHORIZED);
	}
}
