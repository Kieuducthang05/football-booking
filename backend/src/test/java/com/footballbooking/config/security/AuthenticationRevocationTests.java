package com.footballbooking.config.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

class AuthenticationRevocationTests {
	private final User user = User.createCustomer("user@example.test", null, "old-hash", "User");
	private final UserRepository users = mock(UserRepository.class);
	private final DatabaseUserJwtAuthenticationConverter converter = new DatabaseUserJwtAuthenticationConverter(users);

	AuthenticationRevocationTests() {
		ReflectionTestUtils.setField(user, "id", 7L);
		when(users.findById(7L)).thenReturn(Optional.of(user));
	}

	@Test
	void passwordChangeRevokesVersionedAndLegacyTokensButNewTokenWorks() {
		Jwt old = jwt(0L);
		Jwt legacy = jwt(null);
		assertThat(converter.convert(old).isAuthenticated()).isTrue();
		assertThat(converter.convert(legacy).isAuthenticated()).isTrue();
		user.changePassword("new-hash");
		assertThatThrownBy(() -> converter.convert(old)).isInstanceOf(BadCredentialsException.class);
		assertThatThrownBy(() -> converter.convert(legacy)).isInstanceOf(BadCredentialsException.class);
		assertThat(converter.convert(jwt(user.getAuthVersion())).isAuthenticated()).isTrue();
	}

	@Test
	void signedTokensCarryCurrentVersionAndOldSignedTokenIsRejected() {
		var properties = new AuthProperties("test-only-secret-with-at-least-32-bytes", "football-booking-api",
				java.time.Duration.ofMinutes(15), java.time.Duration.ofDays(30), "+84",
				java.time.Duration.ofMinutes(10), java.time.Duration.ofMinutes(1), 5, "");
		var config = new SecurityConfig();
		var key = new javax.crypto.spec.SecretKeySpec(properties.jwtSecret().getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256");
		var tokens = new com.footballbooking.auth.application.TokenService(config.jwtEncoder(key), properties,
				java.time.Clock.systemUTC(), new java.security.SecureRandom());
		var decoder = config.jwtDecoder(key, properties);
		Jwt old = decoder.decode(tokens.createAccessToken(user));
		user.changePassword("new-hash");
		assertThatThrownBy(() -> converter.convert(old)).isInstanceOf(BadCredentialsException.class);
		Jwt fresh = decoder.decode(tokens.createAccessToken(user));
		assertThat(((Number) fresh.getClaims().get("auth_version")).longValue()).isEqualTo(user.getAuthVersion());
		assertThat(converter.convert(fresh).isAuthenticated()).isTrue();
	}

	@Test
	void blockedTokenDoesNotReviveWhenAccountIsReactivated() {
		Jwt old = jwt(0L);
		user.block();
		user.activate();
		assertThatThrownBy(() -> converter.convert(old)).isInstanceOf(BadCredentialsException.class);
		assertThat(converter.convert(jwt(user.getAuthVersion())).isAuthenticated()).isTrue();
	}

	@Test
	void roleChangeDoesNotReviveOldTokenWhenRoleIsChangedBack() {
		Jwt old = jwt(0L);
		user.changeRole(UserRole.OWNER);
		user.changeRole(UserRole.CUSTOMER);
		assertThatThrownBy(() -> converter.convert(old)).isInstanceOf(BadCredentialsException.class);
	}

	@Test
	void profileChangesDoNotRevokeSessions() {
		Jwt token = jwt(0L);
		user.updateProfile("New name", null, null);
		user.changeRole(UserRole.CUSTOMER);
		assertThat(converter.convert(token).isAuthenticated()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"-1", "1.5", "9223372036854775808"})
	void rejectsInvalidNumericVersion(String version) {
		assertThatThrownBy(() -> converter.convert(jwt(new java.math.BigDecimal(version))))
				.isInstanceOf(BadCredentialsException.class);
	}

	@Test
	void rejectsStringVersion() {
		assertThatThrownBy(() -> converter.convert(jwt("0"))).isInstanceOf(BadCredentialsException.class);
	}

	private Jwt jwt(Object version) {
		var builder = Jwt.withTokenValue("test-token").header("alg", "HS256").subject("7")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900)).claim("role", "CUSTOMER");
		if (version != null) builder.claim("auth_version", version);
		return builder.build();
	}
}
