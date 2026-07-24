package com.footballbooking.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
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
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.application.BookingPriceSnapshot;
import com.footballbooking.pricing.application.BookingPricingService;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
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
class PricingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private BookingPricingService bookingPricingService;

	@Autowired
	private FieldPriceRepository fieldPriceRepository;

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
		fieldPriceRepository.deleteAllInBatch();
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void ownerCanReplaceAndReadWeeklyHoursWhileAnyoneCanReadHoursOfActiveStadium() throws Exception {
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

		mockMvc.perform(get("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(7))
				.andExpect(jsonPath("$[6].closed").value(true));

		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("07:00", "21:00")))
				.andExpect(status().isOk());

		assertThat(operatingHoursRepository.count()).isEqualTo(7);
		assertThat(operatingHoursRepository.findByStadiumIdAndDayOfWeek(stadium.getId(), DayOfWeek.MONDAY))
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

		mockMvc.perform(get("/api/owner/stadiums/{id}/operating-hours", stadium.getId())
				.header("Authorization", bearer(tokenService.createAccessToken(anotherOwner))))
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
	void ownerCanManagePricesWhileNegativeAndOverlappingRulesAreRejected() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Owned Stadium", StadiumStatus.ACTIVE);
		Field field = createField(stadium, "Field A");
		String token = tokenService.createAccessToken(owner);

		long morningPriceId = createPrice(
				token,
				field.getId(),
				priceJson("MONDAY", "06:00", "10:00", "100000.00", "2026-01-01", null, "ACTIVE"));

		mockMvc.perform(post("/api/owner/fields/{id}/prices", field.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"MONDAY", "09:00", "11:00", "120000.00", "2026-06-01", null, "ACTIVE")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("FIELD_PRICE_OVERLAP"));

		long adjacentPriceId = createPrice(
				token,
				field.getId(),
				priceJson("MONDAY", "10:00", "12:00", "120000.00", "2026-01-01", null, "ACTIVE"));

		mockMvc.perform(post("/api/owner/fields/{id}/prices", field.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"TUESDAY", "06:00", "10:00", "-1.00", "2026-01-01", null, "ACTIVE")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

		mockMvc.perform(put("/api/owner/field-prices/{id}", morningPriceId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"MONDAY", "06:00", "10:00", "110000.00", "2026-01-01", null, "ACTIVE")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pricePerHour").value(110000.00));

		mockMvc.perform(get("/api/owner/fields/{id}/prices", field.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));

		mockMvc.perform(delete("/api/owner/field-prices/{id}", adjacentPriceId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());

		assertThat(fieldPriceRepository.count()).isEqualTo(1);
	}

	@Test
	void priceRulesUseBothEffectiveDatesAndTimesWhenCheckingOverlap() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Owned Stadium", StadiumStatus.ACTIVE);
		Field field = createField(stadium, "Field A");
		String token = tokenService.createAccessToken(owner);

		createPrice(
				token,
				field.getId(),
				priceJson(
						"FRIDAY", "18:00", "22:00", "150000.00", "2026-01-01", "2026-06-30", "ACTIVE"));
		createPrice(
				token,
				field.getId(),
				priceJson(
						"FRIDAY", "18:00", "22:00", "170000.00", "2026-07-01", null, "ACTIVE"));

		mockMvc.perform(post("/api/owner/fields/{id}/prices", field.getId())
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"FRIDAY", "20:00", "23:00", "160000.00", "2026-06-30", "2026-07-01", "ACTIVE")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("FIELD_PRICE_OVERLAP"));

		assertThat(fieldPriceRepository.count()).isEqualTo(2);
	}

	@Test
	void ownerCannotManageAnotherOwnersPricesAndOwnerStaffCannotUseOwnerOnlyEndpoints() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		User anotherOwner = createUser("another-owner@example.com", UserRole.OWNER);
		User ownerStaff = createUser("staff@example.com", UserRole.OWNER_STAFF);
		Stadium stadium = createStadium(owner, "Owned Stadium", StadiumStatus.ACTIVE);
		Field field = createField(stadium, "Field A");
		long priceId = createPrice(
				tokenService.createAccessToken(owner),
				field.getId(),
				priceJson("MONDAY", "06:00", "10:00", "100000.00", "2026-01-01", null, "ACTIVE"));

		String anotherOwnerToken = tokenService.createAccessToken(anotherOwner);
		mockMvc.perform(get("/api/owner/fields/{id}/prices", field.getId())
				.header("Authorization", bearer(anotherOwnerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/owner/field-prices/{id}", priceId)
				.header("Authorization", bearer(anotherOwnerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"MONDAY", "06:00", "10:00", "1.00", "2026-01-01", null, "ACTIVE")))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/owner/field-prices/{id}", priceId)
				.header("Authorization", bearer(tokenService.createAccessToken(ownerStaff))))
				.andExpect(status().isForbidden());

		assertThat(fieldPriceRepository.findById(priceId)).isPresent();
	}

	@Test
	void closedDaysRejectBookingAndExistingPriceSnapshotDoesNotChange() throws Exception {
		User owner = createUser("owner@example.com", UserRole.OWNER);
		Stadium stadium = createStadium(owner, "Active Stadium", StadiumStatus.ACTIVE);
		Field field = createField(stadium, "Field A");
		String token = tokenService.createAccessToken(owner);
		configureHours(token, stadium.getId());

		long priceId = createPrice(
				token,
				field.getId(),
				priceJson("MONDAY", "06:00", "22:00", "100000.00", "2026-01-01", null, "ACTIVE"));
		LocalDate monday = LocalDate.of(2030, 1, 1)
				.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
		LocalDate sunday = monday.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));

		BookingPriceSnapshot originalSnapshot = bookingPricingService.createSnapshot(
				field.getId(), monday, LocalTime.of(8, 0), LocalTime.of(9, 30));
		assertThat(originalSnapshot.fieldPriceId()).isEqualTo(priceId);
		assertThat(originalSnapshot.unitPrice()).isEqualByComparingTo("100000.00");
		assertThat(originalSnapshot.totalPrice()).isEqualByComparingTo("150000.00");

		assertThatThrownBy(() -> bookingPricingService.createSnapshot(
				field.getId(), sunday, LocalTime.of(8, 0), LocalTime.of(9, 0)))
				.isInstanceOfSatisfying(BusinessException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("OUTSIDE_OPERATING_HOURS"));

		mockMvc.perform(put("/api/owner/field-prices/{id}", priceId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(priceJson(
						"MONDAY", "06:00", "22:00", "120000.00", "2026-01-01", null, "ACTIVE")))
				.andExpect(status().isOk());

		BookingPriceSnapshot newSnapshot = bookingPricingService.createSnapshot(
				field.getId(), monday, LocalTime.of(8, 0), LocalTime.of(9, 30));
		assertThat(originalSnapshot.unitPrice()).isEqualByComparingTo("100000.00");
		assertThat(originalSnapshot.totalPrice()).isEqualByComparingTo("150000.00");
		assertThat(newSnapshot.unitPrice()).isEqualByComparingTo("120000.00");
		assertThat(newSnapshot.totalPrice()).isEqualByComparingTo("180000.00");
	}

	@Test
	void migrationCreatesBothTablesAndRequiredConstraints() {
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

	private void configureHours(String token, Long stadiumId) throws Exception {
		mockMvc.perform(put("/api/owner/stadiums/{id}/operating-hours", stadiumId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(weeklyHoursJson("06:00", "22:00")))
				.andExpect(status().isOk());
	}

	private long createPrice(String token, Long fieldId, String payload) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/owner/fields/{id}/prices", fieldId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andReturn();
		JsonNode response = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		return response.get("id").asLong();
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
				status);
		return stadiumRepository.saveAndFlush(stadium);
	}

	private Field createField(Stadium stadium, String name) {
		return fieldRepository.saveAndFlush(Field.create(
				stadium,
				name,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				10,
				null));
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

	private String priceJson(
			String dayOfWeek,
			String startTime,
			String endTime,
			String pricePerHour,
			String effectiveFrom,
			String effectiveTo,
			String status) {
		String effectiveToJson = effectiveTo == null ? "null" : "\"" + effectiveTo + "\"";
		return """
				{
				  "dayOfWeek":"%s",
				  "startTime":"%s",
				  "endTime":"%s",
				  "pricePerHour":%s,
				  "effectiveFrom":"%s",
				  "effectiveTo":%s,
				  "status":"%s"
				}
				""".formatted(
				dayOfWeek,
				startTime,
				endTime,
				pricePerHour,
				effectiveFrom,
				effectiveToJson,
				status);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
