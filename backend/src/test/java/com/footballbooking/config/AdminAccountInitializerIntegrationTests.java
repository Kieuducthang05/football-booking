package com.footballbooking.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AdminAccountInitializerIntegrationTests extends PostgresIntegrationTest {

	private static final String ADMIN_EMAIL = "bootstrap-admin@example.com";
	private static final String ADMIN_PASSWORD = "BootstrapAdminPassphrase2026!";

	@Autowired
	private AdminAccountInitializer initializer;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@DynamicPropertySource
	static void configureDefaultAdmin(DynamicPropertyRegistry registry) {
		registry.add("app.admin.bootstrap-enabled", () -> true);
		registry.add("app.admin.email", () -> "  Bootstrap-Admin@Example.COM  ");
		registry.add("app.admin.password", () -> ADMIN_PASSWORD);
	}

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void initializesAdminOnceWithEncryptedPasswordAndEnforcesAdminAuthorization(
			CapturedOutput output) throws Exception {
		initializer.run(null);

		User admin = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow();
		assertThat(admin.getFullName()).isEqualTo("System Administrator");
		assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
		assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(admin.getPasswordHash()).isNotEqualTo(ADMIN_PASSWORD);
		assertThat(admin.getPasswordHash()).startsWith("$2");
		assertThat(passwordEncoder.matches(ADMIN_PASSWORD, admin.getPasswordHash())).isTrue();
		String originalPasswordHash = admin.getPasswordHash();

		initializer.run(null);

		assertThat(userRepository.findAll()).singleElement();
		assertThat(userRepository.findByEmail(ADMIN_EMAIL).orElseThrow().getPasswordHash())
				.isEqualTo(originalPasswordHash);
		assertThat(output).doesNotContain(ADMIN_PASSWORD);

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginJson(ADMIN_EMAIL, "wrong-password")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

		String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD).get("accessToken").asText();
		mockMvc.perform(get("/api/admin/users"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/admin/users")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk());

		User customer = User.createCustomer(
				"customer@example.com",
				null,
				passwordEncoder.encode("CustomerPass123"),
				"Booking Customer");
		customer = userRepository.saveAndFlush(customer);
		String customerToken = login(customer.getEmail(), "CustomerPass123").get("accessToken").asText();

		mockMvc.perform(get("/api/admin/users")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
	}

	private JsonNode login(String email, String password) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginJson(email, password)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user.role").exists())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
	}

	private String loginJson(String email, String password) {
		return """
				{"email":"%s","password":"%s"}
				""".formatted(email, password);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
