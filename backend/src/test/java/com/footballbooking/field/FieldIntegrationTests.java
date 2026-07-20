package com.footballbooking.field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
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
class FieldIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private FieldRepository fieldRepository;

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
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerCanCreateListUpdateChangeStatusAndSoftDeleteOwnField() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Central Stadium");
		String token = tokenService.createAccessToken(owner);

		long fieldId = createField(token, stadium.getId(), validFieldJson("  Field   A  "));
		Field created = fieldRepository.findById(fieldId).orElseThrow();
		assertThat(created.getName()).isEqualTo("Field A");
		assertThat(created.getFieldType()).isEqualTo(FieldType.FIVE_A_SIDE);
		assertThat(created.getCapacity()).isEqualTo(10);
		assertThat(created.getStatus()).isEqualTo(FieldStatus.ACTIVE);

		mockMvc.perform(get("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].stadiumId").value(stadium.getId()))
				.andExpect(jsonPath("$[0].name").value("Field A"));

		mockMvc.perform(put("/api/owner/fields/{id}", fieldId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "name":"Field B",
						  "fieldType":"SEVEN_A_SIDE",
						  "surfaceType":"Artificial grass",
						  "capacity":14,
						  "description":"Updated field"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Field B"))
				.andExpect(jsonPath("$.fieldType").value("SEVEN_A_SIDE"));

		mockMvc.perform(patch("/api/owner/fields/{id}/status", fieldId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"INACTIVE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("INACTIVE"));
		assertThat(fieldRepository.findByIdAndStatus(fieldId, FieldStatus.ACTIVE)).isEmpty();

		mockMvc.perform(delete("/api/owner/fields/{id}", fieldId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(fieldRepository.findById(fieldId)).isPresent();
		assertThat(fieldRepository.findById(fieldId).orElseThrow().getStatus())
				.isEqualTo(FieldStatus.INACTIVE);
	}

	@Test
	void duplicateNameWithinStadiumIsRejectedButSameNameInAnotherStadiumIsAllowed() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium firstStadium = createStadium(owner, "First Stadium");
		Stadium secondStadium = createStadium(owner, "Second Stadium");
		String token = tokenService.createAccessToken(owner);

		createField(token, firstStadium.getId(), validFieldJson("Field A"));
		mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", firstStadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validFieldJson(" field a ")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("FIELD_NAME_ALREADY_EXISTS"));

		createField(token, secondStadium.getId(), validFieldJson("Field A"));
		assertThat(fieldRepository.count()).isEqualTo(2);
	}

	@Test
	void ownerCannotManageAnotherOwnersFieldsAndNonOwnerCannotUseFieldApi() throws Exception {
		User firstOwner = createUser("first-owner@example.com", UserRole.OWNER);
		User secondOwner = createUser("second-owner@example.com", UserRole.OWNER);
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		User ownerStaff = createUser("staff@example.com", UserRole.OWNER_STAFF);
		Stadium stadium = createStadium(firstOwner, "Owned Stadium");
		String firstToken = tokenService.createAccessToken(firstOwner);
		String secondToken = tokenService.createAccessToken(secondOwner);
		long fieldId = createField(firstToken, stadium.getId(), validFieldJson("Field A"));

		mockMvc.perform(get("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validFieldJson("Other field")))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/owner/fields/{id}", fieldId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validFieldJson("Changed")))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/owner/fields/{id}/status", fieldId)
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"INACTIVE\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/owner/fields/{id}", fieldId)
				.header("Authorization", bearer(secondToken)))
				.andExpect(status().isNotFound());

		for (User unauthorizedUser : List.of(customer, ownerStaff)) {
			mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
					.header("Authorization", bearer(tokenService.createAccessToken(unauthorizedUser)))
					.contentType(MediaType.APPLICATION_JSON)
					.content(validFieldJson("Unauthorized field")))
					.andExpect(status().isForbidden());
			mockMvc.perform(delete("/api/owner/fields/{id}", fieldId)
					.header("Authorization", bearer(tokenService.createAccessToken(unauthorizedUser))))
					.andExpect(status().isForbidden());
		}

		assertThat(fieldRepository.findById(fieldId).orElseThrow().getName()).isEqualTo("Field A");
		assertThat(fieldRepository.findById(fieldId).orElseThrow().getStatus()).isEqualTo(FieldStatus.ACTIVE);
	}

	@Test
	void fieldTypeCapacityAndDatabaseConstraintsAreEnforced() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Central Stadium");
		String token = tokenService.createAccessToken(owner);

		mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validFieldJson("Field A").replace("FIVE_A_SIDE", "THREE_A_SIDE")))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", stadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(validFieldJson("Field A").replace("\"capacity\":10", "\"capacity\":0")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		assertThat(fieldRepository.count()).isZero();

		Integer foreignKeyCount = jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND table_name = 'fields'
				  AND constraint_name = 'fk_fields_stadium'
				  AND constraint_type = 'FOREIGN KEY'
				""", Integer.class);
		Integer uniqueConstraintCount = jdbcTemplate.queryForObject("""
				SELECT COUNT(*)
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND table_name = 'fields'
				  AND constraint_name = 'uk_fields_stadium_name'
				  AND constraint_type = 'UNIQUE'
				""", Integer.class);
		List<Map<String, Object>> indexes = jdbcTemplate.queryForList("""
				SELECT indexname
				FROM pg_indexes
				WHERE schemaname = 'public' AND tablename = 'fields'
				""");

		assertThat(foreignKeyCount).isEqualTo(1);
		assertThat(uniqueConstraintCount).isEqualTo(1);
		assertThat(indexes).extracting(row -> row.get("indexname"))
				.contains("idx_fields_stadium_id", "idx_fields_status", "ux_fields_stadium_name_ci");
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

	private Stadium createStadium(User owner, String name) {
		Stadium stadium = Stadium.create(
				owner,
				name,
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				new BigDecimal("10.776889"),
				new BigDecimal("106.7008060"),
				"+84901234567",
				StadiumStatus.DRAFT);
		return stadiumRepository.saveAndFlush(stadium);
	}

	private long createField(String token, Long stadiumId, String payload) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/owner/stadiums/{stadiumId}/fields", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andReturn();
		JsonNode response = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		return response.get("id").asLong();
	}

	private String validFieldJson(String name) {
		return """
				{
				  "name":"%s",
				  "fieldType":"FIVE_A_SIDE",
				  "surfaceType":"Natural grass",
				  "capacity":10,
				  "description":"Main field"
				}
				""".formatted(name);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
