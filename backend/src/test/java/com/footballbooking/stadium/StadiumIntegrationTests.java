package com.footballbooking.stadium;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class StadiumIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerCanCreateReadUpdateChangeStatusAndDeactivateOwnStadium() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);

		long stadiumId = createStadium(token, owner.getId() + 999);
		Stadium created = stadiumRepository.findById(stadiumId).orElseThrow();
		assertThat(created.getOwner().getId()).isEqualTo(owner.getId());
		assertThat(created.getName()).isEqualTo("Central Football Stadium");
		assertThat(created.getDistrict()).isNull();
		assertThat(created.getPhone()).isEqualTo("+84901234567");
		assertThat(created.getStatus()).isEqualTo(StadiumStatus.PENDING_APPROVAL);
		assertThat(created.getGoogleMapsUrl()).isEqualTo("https://maps.google.com/?q=central-stadium");

		mockMvc.perform(get("/api/owner/stadiums")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(stadiumId));

		mockMvc.perform(get("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ownerId").value(owner.getId()));

		mockMvc.perform(put("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validUpdateJson()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Updated Stadium"))
				.andExpect(jsonPath("$.phone").value("+84987654321"));

		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"PENDING_APPROVAL\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));

		mockMvc.perform(delete("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(stadiumRepository.findById(stadiumId)).isPresent();
		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getStatus())
				.isEqualTo(StadiumStatus.INACTIVE);
	}

	@Test
	void ownerCannotAccessOrMutateAnotherOwnersStadium() throws Exception {
		User firstOwner = createUser("first-owner@example.com", UserRole.OWNER);
		User secondOwner = createUser("second-owner@example.com", UserRole.OWNER);
		long stadiumId = createStadium(tokenService.createAccessToken(firstOwner), null);
		String secondToken = tokenService.createAccessToken(secondOwner);

		mockMvc.perform(get("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validUpdateJson()))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", stadiumId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"ACTIVE\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/owner/stadiums/{id}", stadiumId)
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());

		assertThat(stadiumRepository.findById(stadiumId).orElseThrow().getStatus())
				.isEqualTo(StadiumStatus.PENDING_APPROVAL);
	}

	@Test
	void customerAndAnonymousUserCannotUseOwnerApi() throws Exception {
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		User ownerStaff = createUser("staff@example.com", UserRole.OWNER_STAFF);
		String customerToken = tokenService.createAccessToken(customer);

		mockMvc.perform(post("/api/owner/stadiums")
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validCreateJson(null)))
				.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/owner/stadiums")
				.header("Authorization", bearer(tokenService.createAccessToken(ownerStaff)))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validCreateJson(null)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/owner/stadiums"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void incompleteVerificationProfileAndInvalidPhoneAreRejected() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);
		List<String> invalidPayloads = List.of(
				validCreateJson(null).replace("https://maps.google.com/?q=central-stadium", "http://invalid.example.com"),
				validCreateJson(null).replace("0901 234 567", "invalid-phone"),
				validCreateJson(null).replace("\"verificationDocuments\":[\"https://files.example.com/license.pdf\"]", "\"verificationDocuments\":[]"));

		for (String payload : invalidPayloads) {
			mockMvc.perform(post("/api/owner/stadiums")
					.header("Authorization", bearer(token))
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		}
		assertThat(stadiumRepository.count()).isZero();
	}

	@Test
	void authenticatedSearchReturnsOnlyActiveStadiumsAndDetailRemainsPublic() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);
		long activeId = createStadium(token, null);
		long draftId = createStadium(token, null);

		mockMvc.perform(patch("/api/owner/stadiums/{id}/status", activeId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"ACTIVE\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STADIUM_STATUS_TRANSITION_NOT_ALLOWED"));

		Stadium approved = stadiumRepository.findById(activeId).orElseThrow();
		approved.changeStatus(StadiumStatus.ACTIVE);
		stadiumRepository.saveAndFlush(approved);

		mockMvc.perform(get("/api/stadiums")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(activeId))
				.andExpect(jsonPath("$.content[0].status").doesNotExist())
				.andExpect(jsonPath("$.content[0].ownerId").doesNotExist());

		mockMvc.perform(get("/api/stadiums/{id}", activeId))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/stadiums/{id}", draftId))
				.andExpect(status().isNotFound());
	}

	@Test
	void migrationCreatesOwnerForeignKeyAndRequiredIndexes() {
		Integer foreignKeyCount = jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND table_name = 'stadiums'
				  AND constraint_name = 'fk_stadiums_owner'
				  AND constraint_type = 'FOREIGN KEY'
				""", Integer.class);
		List<Map<String, Object>> indexes = jdbcTemplate.queryForList("""
				SELECT indexname
				FROM pg_indexes
				WHERE schemaname = 'public' AND tablename = 'stadiums'
				""");

		assertThat(foreignKeyCount).isEqualTo(1);
		assertThat(indexes).extracting(row -> row.get("indexname"))
				.contains(
						"idx_stadiums_owner_id",
						"idx_stadiums_city_district_status",
						"idx_stadiums_status");
	}

	private User createUser(String email, UserRole role) {
		User user = User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				"Test User");
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private long createStadium(String token, Long ownerId) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/owner/stadiums")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validCreateJson(ownerId)))
				.andExpect(status().isCreated())
				.andReturn();
		JsonNode response = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		return response.get("id").asLong();
	}

	private String validCreateJson(Long ownerId) {
		String ownerProperty = ownerId == null ? "" : "\"ownerId\":" + ownerId + ",";
		return """
				{
				  %s
				  "businessName":"  Central   Football Stadium  ",
				  "businessDescription":"  Open every day  ",
				  "representativeName":"Test Owner",
				  "contactEmail":"owner@example.com",
				  "addressLine":"123 Nguyen Hue",
				  "ward":"Ben Nghe",
				  "city":"Ho Chi Minh City",
				  "googleMapsUrl":"https://maps.google.com/?q=central-stadium",
				  "contactPhone":"0901 234 567",
				  "verificationDocuments":["https://files.example.com/license.pdf"]
				}
				""".formatted(ownerProperty);
	}

	private String validUpdateJson() {
		return """
				{
				  "name":"Updated Stadium",
				  "description":"New description",
				  "address":"456 Le Loi",
				  "ward":"Ben Thanh",
				  "city":"Ho Chi Minh City",
				  "latitude":10.773000,
				  "longitude":106.6980000,
				  "phone":"0987 654 321"
				}
				""";
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
