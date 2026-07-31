package com.footballbooking.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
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

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class PricingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private StadiumOperatingHoursRepository operatingHoursRepository;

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
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerCanReplaceAndReadWeeklyHoursWhilePublicReadsActiveStadium() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Active Stadium", StadiumStatus.ACTIVE);
		String token = tokenService.createAccessToken(owner);

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("06:00", "22:00")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(7))
				.andExpect(jsonPath("$[0].dayOfWeek").value("MONDAY"))
				.andExpect(jsonPath("$[6].dayOfWeek").value("SUNDAY"))
				.andExpect(jsonPath("$[6].closed").value(true))
				.andExpect(jsonPath("$[6].openTime").doesNotExist());

		mockMvc.perform(get("/api/stadiums/{id}/operating-hours", stadium.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(7))
				.andExpect(jsonPath("$[0].stadiumId").value(stadium.getId()));

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("07:00", "21:00")))
				.andExpect(status().isOk());

		assertThat(operatingHoursRepository.count()).isEqualTo(7);
		assertThat(operatingHoursRepository.findByStadiumIdAndDayOfWeek(
				stadium.getId(),
				DayOfWeek.MONDAY))
				.get()
				.extracting(item -> item.getOpenTime())
				.isEqualTo(LocalTime.of(7, 0));
	}

	@Test
	void invalidHoursOwnershipAndOwnerRoleAreEnforced() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		User anotherOwner = createUser("another-owner@example.com", UserRole.OWNER);
		User customer = createUser("customer@example.com", UserRole.CUSTOMER);
		Stadium stadium = createStadium(owner, "Owned Stadium", StadiumStatus.ACTIVE);

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(tokenService.createAccessToken(owner)))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("22:00", "06:00")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_OPERATING_HOURS"));

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(tokenService.createAccessToken(anotherOwner)))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("06:00", "22:00")))
				.andExpect(status().isNotFound());

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(tokenService.createAccessToken(customer)))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("06:00", "22:00")))
				.andExpect(status().isForbidden());

		assertThat(operatingHoursRepository.count()).isZero();
	}

	@Test
	void ownerCanReadEmptyHoursOfOwnedDraftStadium() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Draft Stadium", StadiumStatus.DRAFT);
		String token = tokenService.createAccessToken(owner);

		mockMvc.perform(get("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(get("/api/stadiums/{id}/operating-hours", stadium.getId()))
				.andExpect(status().isNotFound());
	}

	@Test
	void legacyFieldPriceEndpointsAreNoLongerMapped() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		String token = tokenService.createAccessToken(owner);

		mockMvc.perform(post("/api/owner/fields/1/prices")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void legacyFieldPricesTableAndOriginalConstraintsRemainIntact() {
		List<Map<String, Object>> tables = jdbcTemplate.queryForList("""
				SELECT table_name
				FROM information_schema.tables
				WHERE table_schema = 'public'
				  AND table_name IN ('stadium_operating_hours', 'field_prices')
				""");
		List<Map<String, Object>> constraints = jdbcTemplate.queryForList("""
				SELECT constraint_name
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND constraint_name IN (
				      'fk_operating_hours_stadium',
				      'uk_operating_hours_stadium_day',
				      'ck_operating_hours_times',
				      'fk_field_prices_field',
				      'ck_field_prices_times',
				      'ck_field_prices_amount',
				      'ck_field_prices_effective_dates'
				  )
				""");

		assertThat(tables).extracting(row -> row.get("table_name"))
				.containsExactlyInAnyOrder("stadium_operating_hours", "field_prices");
		assertThat(constraints).extracting(row -> row.get("constraint_name"))
				.containsExactlyInAnyOrder(
						"fk_operating_hours_stadium",
						"uk_operating_hours_stadium_day",
						"ck_operating_hours_times",
						"fk_field_prices_field",
						"ck_field_prices_times",
						"ck_field_prices_amount",
						"ck_field_prices_effective_dates");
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

	private Stadium createStadium(User owner, String name, StadiumStatus status) {
		return stadiumRepository.saveAndFlush(Stadium.create(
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
				status));
	}

	private String weeklyHoursJson(String openTime, String closeTime) {
		return """
				{
				  "hours": [
				    {"dayOfWeek":"MONDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"TUESDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"WEDNESDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"THURSDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"FRIDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"SATURDAY", "openTime":"%s", "closeTime":"%s", "closed":false},
				    {"dayOfWeek":"SUNDAY", "openTime":null, "closeTime":null, "closed":true}
				  ]
				}
				""".formatted(
				openTime, closeTime,
				openTime, closeTime,
				openTime, closeTime,
				openTime, closeTime,
				openTime, closeTime,
				openTime, closeTime);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
