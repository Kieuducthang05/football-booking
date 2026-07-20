package com.footballbooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserStatus;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class UserProfileIntegrationTests extends PostgresIntegrationTest {

	private static final String PASSWORD = "StrongPass123";
	private static final String NEW_PASSWORD = "NewStrongPass456";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void cleanDatabase() {
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void profileEndpointsRequireAuthentication() throws Exception {
		mockMvc.perform(get("/api/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
		mockMvc.perform(patch("/api/users/me")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(patch("/api/users/me/password")
				.contentType(MediaType.APPLICATION_JSON)
				.content(passwordJson(PASSWORD, NEW_PASSWORD)))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(delete("/api/users/me"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void getProfileReturnsTheCurrentUserWithoutSensitiveData() throws Exception {
		register("customer@example.com", "+84901234567", "Customer One");
		String accessToken = login("customer@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(get("/api/users/me").header("Authorization", bearer(accessToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("customer@example.com"))
				.andExpect(jsonPath("$.fullName").value("Customer One"))
				.andExpect(jsonPath("$.phone").value("+84901234567"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.createdAt").exists())
				.andExpect(jsonPath("$.updatedAt").exists())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.deletedAt").doesNotExist())
				.andExpect(jsonPath("$.version").doesNotExist());
	}

	@Test
	void updateProfileOnlyChangesAllowedFieldsAndNormalizesValues() throws Exception {
		register("customer@example.com", "+84901234567", "Customer One");
		User before = userRepository.findByEmail("customer@example.com").orElseThrow();
		Long originalId = before.getId();
		String accessToken = login("customer@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "id": 999999,
						  "email": "attacker@example.com",
						  "fullName": "  Nguyen   Van B  ",
						  "phone": "0909-888-777",
						  "avatarUrl": "https://cdn.example.com/avatar.png",
						  "role": "ADMIN",
						  "status": "BLOCKED",
						  "createdAt": "2000-01-01T00:00:00Z"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(originalId))
				.andExpect(jsonPath("$.email").value("customer@example.com"))
				.andExpect(jsonPath("$.fullName").value("Nguyen Van B"))
				.andExpect(jsonPath("$.phone").value("+84909888777"))
				.andExpect(jsonPath("$.avatarUrl").value("https://cdn.example.com/avatar.png"))
				.andExpect(jsonPath("$.role").value("CUSTOMER"))
				.andExpect(jsonPath("$.status").value("ACTIVE"));

		User updated = userRepository.findById(originalId).orElseThrow();
		assertThat(updated.getEmail()).isEqualTo("customer@example.com");
		assertThat(updated.getRole().name()).isEqualTo("CUSTOMER");
		assertThat(updated.getStatus()).isEqualTo(UserStatus.ACTIVE);
	}

	@Test
	void updateProfileCanClearOptionalFieldsWithoutClearingOmittedFields() throws Exception {
		register("customer@example.com", "+84901234567", "Customer One");
		String accessToken = login("customer@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"avatarUrl\":\"https://cdn.example.com/avatar.png\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phone").value("+84901234567"));

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phone\":null,\"avatarUrl\":\" \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phone").doesNotExist())
				.andExpect(jsonPath("$.avatarUrl").doesNotExist())
				.andExpect(jsonPath("$.fullName").value("Customer One"));
	}

	@Test
	void duplicatePhoneIsRejectedAndOriginalProfileRemainsUnchanged() throws Exception {
		register("first@example.com", "+84901111111", "First User");
		register("second@example.com", "+84902222222", "Second User");
		String accessToken = login("second@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"phone\":\"0901 111 111\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PHONE_ALREADY_EXISTS"));

		assertThat(userRepository.findByEmail("second@example.com").orElseThrow().getPhone())
				.isEqualTo("+84902222222");
	}

	@Test
	void invalidEditableFieldsAreRejected() throws Exception {
		register("customer@example.com", null, "Customer One");
		String accessToken = login("customer@example.com", PASSWORD).get("accessToken").asText();

		for (String payload : new String[] {
				"{\"fullName\":\" \"}",
				"{\"phone\":\"not-a-phone\"}",
				"{\"avatarUrl\":\"javascript:alert(1)\"}"
		}) {
			mockMvc.perform(patch("/api/users/me")
					.header("Authorization", bearer(accessToken))
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
	}

	@Test
	void tokenOwnerCanOnlyUpdateTheirOwnProfile() throws Exception {
		register("first@example.com", null, "First User");
		register("second@example.com", null, "Second User");
		User secondBefore = userRepository.findByEmail("second@example.com").orElseThrow();
		String firstToken = login("first@example.com", PASSWORD).get("accessToken").asText();

		mockMvc.perform(patch("/api/users/me")
				.header("Authorization", bearer(firstToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"id\":%d,\"fullName\":\"Updated First\"}".formatted(secondBefore.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("first@example.com"));

		assertThat(userRepository.findByEmail("first@example.com").orElseThrow().getFullName())
				.isEqualTo("Updated First");
		assertThat(userRepository.findByEmail("second@example.com").orElseThrow().getFullName())
				.isEqualTo("Second User");
	}

	@Test
	void passwordChangeRequiresCurrentPasswordHashesTheNewPasswordAndRevokesRefreshTokens() throws Exception {
		register("customer@example.com", null, "Customer One");
		JsonNode session = login("customer@example.com", PASSWORD);
		String accessToken = session.get("accessToken").asText();
		String refreshToken = session.get("refreshToken").asText();

		mockMvc.perform(patch("/api/users/me/password")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(passwordJson("WrongPassword123", NEW_PASSWORD)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));

		mockMvc.perform(patch("/api/users/me/password")
				.header("Authorization", bearer(accessToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(passwordJson(PASSWORD, NEW_PASSWORD)))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));

		User updated = userRepository.findByEmail("customer@example.com").orElseThrow();
		assertThat(updated.getPasswordHash()).isNotEqualTo(NEW_PASSWORD);
		assertThat(passwordEncoder.matches(NEW_PASSWORD, updated.getPasswordHash())).isTrue();
		assertLoginRejected("customer@example.com", PASSWORD);
		assertThat(login("customer@example.com", NEW_PASSWORD).get("accessToken").asText()).isNotBlank();
		assertRefreshRejected(refreshToken);
	}

	@Test
	void deleteAccountSoftDeletesUserAndRevokesEverySession() throws Exception {
		register("customer@example.com", null, "Customer One");
		JsonNode firstSession = login("customer@example.com", PASSWORD);
		JsonNode secondSession = login("customer@example.com", PASSWORD);
		Long userId = userRepository.findByEmail("customer@example.com").orElseThrow().getId();

		mockMvc.perform(delete("/api/users/me")
				.header("Authorization", bearer(firstSession.get("accessToken").asText())))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));

		User deleted = userRepository.findById(userId).orElseThrow();
		assertThat(userRepository.count()).isEqualTo(1);
		assertThat(deleted.getStatus()).isEqualTo(UserStatus.DELETED);
		assertThat(deleted.getDeletedAt()).isNotNull();
		assertRefreshRejected(firstSession.get("refreshToken").asText());
		assertRefreshRejected(secondSession.get("refreshToken").asText());
		assertLoginRejected("customer@example.com", PASSWORD);
		mockMvc.perform(get("/api/users/me")
				.header("Authorization", bearer(secondSession.get("accessToken").asText())))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void passwordRequestDiagnosticStringRedactsBothSecrets() {
		String diagnostic = new com.footballbooking.user.api.ChangePasswordRequest(
				PASSWORD, NEW_PASSWORD).toString();

		assertThat(diagnostic)
				.contains("[REDACTED]")
				.doesNotContain(PASSWORD)
				.doesNotContain(NEW_PASSWORD);
	}

	private void register(String email, String phone, String fullName) throws Exception {
		String phoneProperty = phone == null ? "" : ",\"phone\":\"" + phone + "\"";
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"%s","fullName":"%s"%s}
						""".formatted(email, PASSWORD, fullName, phoneProperty)))
				.andExpect(status().isCreated());
	}

	private JsonNode login(String email, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isOk())
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
	}

	private void assertLoginRejected(String email, String password) throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	private void assertRefreshRejected(String refreshToken) throws Exception {
		mockMvc.perform(post("/api/auth/refresh-token")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
	}

	private String passwordJson(String currentPassword, String newPassword) {
		return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}"
				.formatted(currentPassword, newPassword);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
