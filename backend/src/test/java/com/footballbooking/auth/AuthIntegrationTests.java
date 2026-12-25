package com.footballbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.config.security.AuthProperties;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

// MockMvc tests share one client IP. AuthRateLimitFilterTests exercises the quota separately.
@SpringBootTest(properties = "app.security.auth-rate-limit.enabled=false")
@AutoConfigureMockMvc
class AuthIntegrationTests extends PostgresIntegrationTest {

	private static final String PASSWORD = "StrongPass123";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private com.footballbooking.auth.infrastructure.PasswordResetCodeRepository passwordResetCodeRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtDecoder jwtDecoder;

	@Autowired
	private JwtEncoder jwtEncoder;

	@Autowired
	private AuthProperties authProperties;

	@Autowired
	private com.footballbooking.auth.application.AuthService authService;

	private ExecutorService executor;

	@BeforeEach
	void cleanDatabase() {
		jdbcTemplate.update("delete from password_reset_codes");
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterEach
	void shutdownExecutor() {
		executor.shutdownNow();
	}

	@Test
	void registerNormalizesDataAndAlwaysCreatesAnActiveCustomer() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(registerJson("  Customer@Example.COM  ", "0901 234 567")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value("customer@example.com"))
				.andExpect(jsonPath("$.phone").value("+84901234567"))
				.andExpect(jsonPath("$.fullName").value("Nguyen Van A"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		User stored = userRepository.findByEmail("customer@example.com").orElseThrow();
		assertThat(stored.getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, stored.getPasswordHash())).isTrue();
	}

	@Test
	void registerRejectsInvalidPayloads() throws Exception {
		List<String> payloads = List.of(
				registerJson("not-an-email", "+84901234567"),
				"{\"email\":\"a@example.com\",\"password\":\"short\",\"fullName\":\"Nguyen Van A\"}",
				"{\"email\":\"a@example.com\",\"password\":\"StrongPass123\",\"fullName\":\" \"}",
				registerJson("a@example.com", "invalid-phone"));

		for (String payload : payloads) {
			mockMvc.perform(post("/api/auth/register")
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
	}

	@Test
	void duplicateEmailAndPhoneAreRejectedCaseInsensitively() throws Exception {
		register("first@example.com", "+84901234567");

		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(registerJson("FIRST@EXAMPLE.COM", "+84909999999")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));

		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(registerJson("second@example.com", "0901-234-567")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHONE_ALREADY_EXISTS"));
	}

	@Test
	void publicRegistrationCannotChooseRoleOrStatus() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "email":"customer@example.com",
						  "password":"StrongPass123",
						  "fullName":"Nguyen Van A",
						  "role":"ADMIN",
						  "status":"BLOCKED"
						}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	void concurrentRegistrationCreatesAtMostOneUser() throws Exception {
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> request = () -> performConcurrent(ready, start,
				registerJson("race@example.com", "+84908888888"), "/api/auth/register");

		List<Integer> statuses = runConcurrently(ready, start, request, request);

		assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		assertThat(userRepository.findAll()).hasSize(1);
	}

	@Test
	void loginReturnsValidClaimsAndMeReturnsCurrentUser() throws Exception {
		register("customer@example.com", "+84901234567");
		JsonNode session = login("customer@example.com", PASSWORD);
		String accessToken = session.get("accessToken").asText();

		assertThat(session.get("tokenType").asText()).isEqualTo("Bearer");
		assertThat(session.get("expiresIn").asLong()).isEqualTo(900);
		assertThat(session.get("refreshToken").asText()).isNotBlank();
		var jwt = jwtDecoder.decode(accessToken);
		assertThat(jwt.getClaimAsString("iss")).isEqualTo(authProperties.issuer());
		assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
		assertThat(jwt.getClaimAsString("type")).isEqualTo("access");
		assertThat(jwt.getId()).isNotBlank();
		String storedTokenHash = jdbcTemplate.queryForObject(
				"select token_hash from refresh_tokens where user_id = ?",
				String.class,
				Long.valueOf(jwt.getSubject()));
		assertThat(storedTokenHash)
				.hasSize(64)
				.isNotEqualTo(session.get("refreshToken").asText());

		mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("customer@example.com"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void invalidCredentialsAndInactiveAccountsUseTheSamePublicError() throws Exception {
		register("customer@example.com", null);
		assertInvalidLogin("missing@example.com", PASSWORD);
		assertInvalidLogin("customer@example.com", "WrongPassword123");

		User user = userRepository.findByEmail("customer@example.com").orElseThrow();
		user.block();
		userRepository.saveAndFlush(user);
		assertInvalidLogin("customer@example.com", PASSWORD);

		user = userRepository.findByEmail("customer@example.com").orElseThrow();
		user.softDelete(Instant.now());
		userRepository.saveAndFlush(user);
		assertInvalidLogin("customer@example.com", PASSWORD);
	}

	@Test
	void privateApiRejectsMissingTamperedExpiredWrongIssuerAndWrongTypeTokens() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		String valid = login("customer@example.com", PASSWORD).get("accessToken").asText();

		assertTokenRejected(null, "INVALID_TOKEN");
		assertTokenRejected(tamper(valid), "INVALID_TOKEN");
		assertTokenRejected(customToken(user, Instant.now().minusSeconds(300), Instant.now().minusSeconds(120),
				authProperties.issuer(), "access"), "TOKEN_EXPIRED");
		assertTokenRejected(customToken(user, Instant.now(), Instant.now().plusSeconds(300),
				"wrong-issuer", "access"), "INVALID_TOKEN");
		assertTokenRejected(customToken(user, Instant.now(), Instant.now().plusSeconds(300),
				authProperties.issuer(), "refresh"), "INVALID_TOKEN");
	}

	@ParameterizedTest
	@EnumSource(UserRole.class)
	void endpointAuthorizationMatchesEveryRole(UserRole role) throws Exception {
		createUser(role.name().toLowerCase() + "@example.com", role);
		String token = login(role.name().toLowerCase() + "@example.com", PASSWORD)
				.get("accessToken").asText();

		int ownerStatus = mockMvc.perform(get("/api/owner/not-implemented")
				.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
		int adminStatus = mockMvc.perform(get("/api/admin/not-implemented")
				.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();

		if (role == UserRole.OWNER || role == UserRole.OWNER_STAFF) {
			assertThat(ownerStatus).isEqualTo(404);
		}
		else {
			assertThat(ownerStatus).isEqualTo(403);
		}
		assertThat(adminStatus).isEqualTo(role == UserRole.ADMIN ? 404 : 403);
	}

	@Test
	void forbiddenResponseUsesTheStandardErrorContract() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(get("/api/admin/not-implemented")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403))
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.path").value("/api/admin/not-implemented"))
				.andExpect(jsonPath("$.trace").doesNotExist());
	}

	@Test
	void authenticationDtosRedactSecretsFromDiagnosticStrings() {
		String loginText = new com.footballbooking.auth.api.LoginRequest(
				"customer@example.com", PASSWORD).toString();
		String refreshText = new com.footballbooking.auth.api.RefreshTokenRequest(
				"raw-refresh-token").toString();

		assertThat(loginText).contains("[REDACTED]").doesNotContain(PASSWORD);
		assertThat(refreshText).contains("[REDACTED]").doesNotContain("raw-refresh-token");
	}

	@Test
	void anAccountBlockedAfterLoginCannotKeepUsingItsAccessToken() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("accessToken").asText();
		user.block();
		userRepository.saveAndFlush(user);

		assertTokenRejected(token, "INVALID_TOKEN");
	}

	@Test
	void refreshRotatesTokenAndOldTokenCannotBeUsedAgain() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		String oldToken = login("customer@example.com", PASSWORD).get("refreshToken").asText();

		JsonNode refreshed = refresh(oldToken, 200);
		String newToken = refreshed.get("refreshToken").asText();
		assertThat(newToken).isNotEqualTo(oldToken);
		assertThat(refreshed.get("accessToken").asText()).isNotBlank();
		refresh(oldToken, 401);
		refresh(newToken, 401);
	}

	@Test
	void concurrentRefreshAllowsOnlyOneRequest() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		String payload = refreshJson(token);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> request = () -> performConcurrent(ready, start, payload, "/api/auth/refresh-token");

		List<Integer> statuses = runConcurrently(ready, start, request, request);
		assertThat(statuses).containsExactlyInAnyOrder(200, 401);
	}

	@Test
	void expiredRefreshTokenIsRejected() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		jdbcTemplate.update(
				"update refresh_tokens set expires_at = current_timestamp - interval '1 minute' where user_id = ?",
				user.getId());

		refresh(token, 401);
	}

	@Test
	void previousAccessAndRefreshTokensRemainRevokedAfterAccountReactivation() throws Exception {
		User user = createUser("reactivated@example.com", UserRole.CUSTOMER);
		JsonNode session = login(user.getEmail(), PASSWORD);
		user.block();
		user = userRepository.saveAndFlush(user);
		user.activate();
		user = userRepository.saveAndFlush(user);
		refresh(session.get("refreshToken").asText(), 401);
		assertTokenRejected(session.get("accessToken").asText(), "INVALID_TOKEN");
		assertThat(login(user.getEmail(), PASSWORD).get("accessToken").asText()).isNotBlank();
	}

	@Test
	void logoutIsIdempotentAndRevokesTheSession() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		JsonNode session = login("customer@example.com", PASSWORD);
		String token = session.get("refreshToken").asText();
		String accessToken = session.get("accessToken").asText();

		for (int index = 0; index < 2; index++) {
			mockMvc.perform(post("/api/auth/logout")
					.contentType(MediaType.APPLICATION_JSON)
					.content(refreshJson(token)))
					.andExpect(status().isNoContent())
					.andExpect(content().string(""));
		}
		refresh(token, 401);
		mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
				.andExpect(status().isOk());
	}

	@Test
	void logoutWithRotatedTokenRevokesDescendantsButPreservesIndependentLogin() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		String original = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		String independent = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		String replacement = refresh(original, 200).get("refreshToken").asText();
		String latest = refresh(replacement, 200).get("refreshToken").asText();

		for (int i = 0; i < 2; i++) {
			mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
					.content(refreshJson(original))).andExpect(status().isNoContent());
		}
		// Check the live descendant first: replaying an old token would itself revoke the family.
		refresh(latest, 401);
		refresh(independent, 200);
	}

	@Test
	void unknownLogoutTokenDoesNotRevokeExistingLogin() throws Exception {
		createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
				.content(refreshJson("unknown-token"))).andExpect(status().isNoContent());
		refresh(token, 200);
	}

	@Test
	@org.junit.jupiter.api.Timeout(30)
	void concurrentLogoutAndRotationLeaveNoLiveRefreshToken() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		String token = login("customer@example.com", PASSWORD).get("refreshToken").asText();
		String payload = refreshJson(token);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		List<Integer> statuses = runConcurrently(ready, start,
				() -> performConcurrent(ready, start, payload, "/api/auth/refresh-token"),
				() -> performConcurrent(ready, start, payload, "/api/auth/logout"));
		assertThat(statuses.get(0)).isIn(200, 401);
		assertThat(statuses.get(1)).isEqualTo(204);
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from refresh_tokens where user_id = ? and revoked_at is null",
				Long.class, user.getId())).isZero();
	}

	@Test
	void resetCodePersistsIssuanceVersionAndCannotUndoPasswordChange() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		passwordResetCodeRepository.saveAndFlush(new com.footballbooking.auth.domain.PasswordResetCode(
				user, passwordEncoder.encode("123456"), Instant.now().plusSeconds(600), 5));
		user.changePassword(passwordEncoder.encode("ChangedPass123"));
		userRepository.saveAndFlush(user);
		mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"customer@example.com","code":"123456","newPassword":"AttackerPass123"}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PASSWORD_RESET_CODE_INVALID"));
		assertThat(passwordEncoder.matches("ChangedPass123",
				userRepository.findById(user.getId()).orElseThrow().getPasswordHash())).isTrue();
	}

	@Test
	@org.junit.jupiter.api.Timeout(40)
	void concurrentResetConsumesCodeOnceAndRevokesPriorAccessAndRefreshTokens() throws Exception {
		User user = createUser("customer@example.com", UserRole.CUSTOMER);
		long originalVersion = user.getAuthVersion();
		JsonNode session = login(user.getEmail(), PASSWORD);
		passwordResetCodeRepository.saveAndFlush(new com.footballbooking.auth.domain.PasswordResetCode(
				user, passwordEncoder.encode("123456"), Instant.now().plusSeconds(600), 5));
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		List<String> passwords = List.of("FirstReplacement123", "SecondReplacement123");
		List<Future<Integer>> attempts = new ArrayList<>();
		try {
			for (String replacement : passwords) {
				attempts.add(executor.submit(() -> {
					ready.countDown();
					if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
						throw new IllegalStateException("Reset test start timed out");
					}
					// Each HTTP invocation enters its own proxied service transaction.
					return mockMvc.perform(post("/api/auth/reset-password")
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"email":"customer@example.com","code":"123456","newPassword":"%s"}
									""".formatted(replacement)))
							.andReturn().getResponse().getStatus();
				}));
			}
			assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> attempt : attempts) {
				statuses.add(attempt.get(15, java.util.concurrent.TimeUnit.SECONDS));
			}
			assertThat(statuses).containsExactlyInAnyOrder(204, 400);
			User updated = userRepository.findById(user.getId()).orElseThrow();
			assertThat(updated.getAuthVersion()).isEqualTo(originalVersion + 1);
			assertThat(passwordEncoder.matches(passwords.get(statuses.indexOf(204)), updated.getPasswordHash())).isTrue();
			assertThat(passwordEncoder.matches(passwords.get(statuses.indexOf(400)), updated.getPasswordHash())).isFalse();
			assertThat(jdbcTemplate.queryForObject(
					"select count(*) from password_reset_codes where user_id = ? and used_at is not null",
					Long.class, user.getId())).isEqualTo(1L);
			mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + session.get("accessToken").asText()))
					.andExpect(status().isUnauthorized());
			refresh(session.get("refreshToken").asText(), 401);
		}
		finally {
			start.countDown();
			attempts.forEach(attempt -> attempt.cancel(true));
		}
	}

	@Test
	void passwordResetEndpointsArePublicAndDoNotRevealUnknownEmails() throws Exception {
		mockMvc.perform(post("/api/auth/forgot-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"missing@example.com\"}"))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If an active account exists for this email, a reset code has been sent"));

		mockMvc.perform(post("/api/auth/reset-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "email":"missing@example.com",
						  "code":"123456",
						  "newPassword":"NewStrongPass123"
						}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("PASSWORD_RESET_CODE_INVALID"));
	}

	@Test
	void passwordResetRejectsCodesThatAreNotExactlySixDigits() throws Exception {
		mockMvc.perform(post("/api/auth/reset-password")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "email":"customer@example.com",
						  "code":"12345x",
						  "newPassword":"NewStrongPass123"
						}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.validationErrors.code").exists());
	}

	@Test
	void thirdPartyGoogleEmailCannotPersistAnIdentityOrSessionForAnExistingAdmin() {
		User user = createUser("existing-admin@example.test", UserRole.ADMIN);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> authService.loginWithGoogle(
				new com.footballbooking.auth.application.GoogleUserProfile(
						"unlinked-subject", user.getEmail(), "Google User", null, false),
				new com.footballbooking.auth.application.ClientMetadata(null, null)))
				.isInstanceOfSatisfying(com.footballbooking.common.exception.BusinessException.class,
						error -> assertThat(error.getCode()).isEqualTo("GOOGLE_CREDENTIAL_INVALID"));
		assertThat(jdbcTemplate.queryForObject("select count(*) from user_identities where user_id = ?", Long.class, user.getId())).isZero();
		assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_tokens where user_id = ?", Long.class, user.getId())).isZero();
	}

	@Test
	void googleLoginEndpointIsPublicAndReportsMissingConfiguration() throws Exception {
		mockMvc.perform(post("/api/auth/google")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"credential\":\"header.payload.signature\"}"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("GOOGLE_LOGIN_NOT_CONFIGURED"));
	}

	private User createUser(String email, UserRole role) {
		User user = User.createCustomer(email, null, passwordEncoder.encode(PASSWORD), "Test User");
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private void register(String email, String phone) throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(registerJson(email, phone)))
				.andExpect(status().isCreated());
	}

	private JsonNode login(String email, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"%s"}
						""".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
	}

	private JsonNode refresh(String token, int expectedStatus) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/refresh-token")
				.contentType(MediaType.APPLICATION_JSON)
				.content(refreshJson(token)))
				.andExpect(status().is(expectedStatus))
				.andReturn();
		if (expectedStatus != 200) {
			assertThat(objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
					.get("code").asText()).isEqualTo("REFRESH_TOKEN_INVALID");
			return null;
		}
		return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
	}

	private void assertInvalidLogin(String email, String password) throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
				.andExpect(jsonPath("$.message").value("Email or password is invalid"));
	}

	private void assertTokenRejected(String token, String code) throws Exception {
		var request = get("/api/auth/me");
		if (token != null) {
			request.header("Authorization", "Bearer " + token);
		}
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(code));
	}

	private String customToken(User user, Instant issuedAt, Instant expiresAt, String issuer, String type) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.subject(user.getId().toString())
				.id("test-jti-" + System.nanoTime())
				.claim("role", user.getRole().name())
				.claim("type", type)
				.build();
		return jwtEncoder.encode(JwtEncoderParameters.from(
				JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
	}

	private String tamper(String token) {
		String[] segments = token.split("\\.");
		char first = segments[2].charAt(0);
		segments[2] = (first == 'A' ? 'B' : 'A') + segments[2].substring(1);
		return String.join(".", segments);
	}

	private String registerJson(String email, String phone) {
		String phoneProperty = phone == null ? "" : ",\"phone\":\"" + phone + "\"";
		return """
				{"email":"%s","password":"%s","fullName":"  Nguyen   Van A  "%s}
				""".formatted(email, PASSWORD, phoneProperty);
	}

	private String refreshJson(String token) {
		return "{\"refreshToken\":\"%s\"}".formatted(token);
	}

	private int performConcurrent(
			CountDownLatch ready,
			CountDownLatch start,
			String payload,
			String endpoint) throws Exception {
		ready.countDown();
		start.await();
		return mockMvc.perform(post(endpoint)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andReturn()
				.getResponse()
				.getStatus();
	}

	private List<Integer> runConcurrently(
			CountDownLatch ready,
			CountDownLatch start,
			Callable<Integer> first,
			Callable<Integer> second) throws Exception {
		List<Future<Integer>> futures = new ArrayList<>();
		futures.add(executor.submit(first));
		futures.add(executor.submit(second));
		ready.await();
		start.countDown();
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> future : futures) {
			statuses.add(future.get());
		}
		return statuses;
	}
}
