package com.footballbooking.auth.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.AuthProperties;

class GoogleEmailAuthorityTests {
	private final JwtDecoder decoder = mock(JwtDecoder.class);
	private GoogleIdTokenVerifier verifier() {
		var properties = mock(AuthProperties.class);
		when(properties.googleClientId()).thenReturn("client-id");
		var verifier = new GoogleIdTokenVerifier(properties);
		// Test the claims mapping after the established decoder, without network requests.
		ReflectionTestUtils.setField(verifier, "decoder", decoder);
		return verifier;
	}

	@ParameterizedTest
	@CsvSource({"user@gmail.com,,true", "USER@GMAIL.COM,,true", "user@example.test,example.test,true",
		"user@example.test,,false", "user@gmail.com.example.test,,false", "user@example.test,' ',false"})
	void distinguishesGoogleHostedEmailFromVerifiedThirdPartyEmail(String email, String hostedDomain, boolean authoritative) {
		var builder = Jwt.withTokenValue("test-only-credential").header("alg", "RS256").subject("google-subject")
				.claim("email", email).claim("email_verified", true).claim("name", "User");
		if (hostedDomain != null) builder.claim("hd", hostedDomain);
		when(decoder.decode("credential")).thenReturn(builder.build());
		assertThat(verifier().verify("credential").emailAuthoritative()).isEqualTo(authoritative);
	}

	@ParameterizedTest
	@ValueSource(strings = {"gmail.com", "example.test"})
	void hostedEmailStillRequiresTheVerifiedEmailClaim(String domain) {
		when(decoder.decode("credential")).thenReturn(Jwt.withTokenValue("test-only-credential")
				.header("alg", "RS256").subject("subject").claim("email", "user@" + domain)
				.claim("email_verified", false).claim("hd", domain).build());
		assertThatThrownBy(() -> verifier().verify("credential"))
				.isInstanceOfSatisfying(BusinessException.class,
						error -> assertThat(error.getCode()).isEqualTo("GOOGLE_CREDENTIAL_INVALID"));
	}
}
