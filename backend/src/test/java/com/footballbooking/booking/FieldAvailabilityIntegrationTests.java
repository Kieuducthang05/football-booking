package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class FieldAvailabilityIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private FieldPriceRepository fieldPriceRepository;

	@Autowired
	private StadiumOperatingHoursRepository operatingHoursRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		bookingRepository.deleteAllInBatch();
		fieldPriceRepository.deleteAllInBatch();
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void returnsPricedSlotsOnlyInsideOperatingHoursIncludingPartialFinalSlot() throws Exception {
		AvailabilityFixture fixture = createFixture(StadiumStatus.ACTIVE);
		LocalDate date = future(DayOfWeek.MONDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(11, 0));
		createPrice(
				fixture.field(), date, LocalTime.of(5, 30), LocalTime.of(8, 30), "100000.00");

		MvcResult result = mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].unitPrice").value(100000.00))
				.andExpect(jsonPath("$[0].totalPrice").value(100000.00))
				.andExpect(jsonPath("$[2].totalPrice").value(50000.00))
				.andReturn();

		JsonNode slots = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		assertThat(LocalTime.parse(slots.get(0).get("startTime").asText())).isEqualTo("06:00");
		assertThat(LocalTime.parse(slots.get(2).get("endTime").asText())).isEqualTo("08:30");
	}

	@Test
	void inactiveResourcesAndClosedDaysReturnNoSlots() throws Exception {
		AvailabilityFixture inactiveFieldFixture = createFixture(StadiumStatus.ACTIVE);
		LocalDate date = future(DayOfWeek.TUESDAY);
		configureOpenDay(
				inactiveFieldFixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(10, 0));
		createPrice(
				inactiveFieldFixture.field(), date, LocalTime.of(6, 0), LocalTime.of(10, 0), "100000.00");
		inactiveFieldFixture.field().changeStatus(FieldStatus.INACTIVE);
		fieldRepository.saveAndFlush(inactiveFieldFixture.field());

		mockMvc.perform(get("/api/fields/{fieldId}/availability", inactiveFieldFixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		AvailabilityFixture closedFixture = createFixture(StadiumStatus.ACTIVE);
		operatingHoursRepository.saveAndFlush(StadiumOperatingHours.create(
				closedFixture.stadium(), date.getDayOfWeek(), null, null, true));
		createPrice(closedFixture.field(), date, LocalTime.of(6, 0), LocalTime.of(10, 0), "100000.00");

		mockMvc.perform(get("/api/fields/{fieldId}/availability", closedFixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		AvailabilityFixture inactiveStadiumFixture = createFixture(StadiumStatus.INACTIVE);
		configureOpenDay(
				inactiveStadiumFixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(10, 0));
		createPrice(
				inactiveStadiumFixture.field(), date, LocalTime.of(6, 0), LocalTime.of(10, 0), "100000.00");

		mockMvc.perform(get("/api/fields/{fieldId}/availability", inactiveStadiumFixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void onlyPendingAndConfirmedStatusesOccupySlots() throws Exception {
		AvailabilityFixture fixture = createFixture(StadiumStatus.ACTIVE);
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(10, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(10, 0), "100000.00");
		long bookingId = insertBooking(
				fixture.customer(), fixture.field(), date,
				LocalTime.of(6, 15), LocalTime.of(6, 45), BookingStatus.CANCELLED);

		assertSlotCount(fixture.field(), date, 4);

		for (BookingStatus status : List.of(
				BookingStatus.PENDING_PAYMENT,
				BookingStatus.PENDING_CONFIRMATION,
				BookingStatus.CONFIRMED)) {
			updateStatus(bookingId, status);
			assertSlotCount(fixture.field(), date, 3);
		}

		for (BookingStatus status : List.of(
				BookingStatus.CANCELLED,
				BookingStatus.REJECTED,
				BookingStatus.EXPIRED,
				BookingStatus.COMPLETED)) {
			updateStatus(bookingId, status);
			assertSlotCount(fixture.field(), date, 4);
		}
	}

	@Test
	void partialOverlapsRemoveBothAffectedSlotsWhileTouchingEdgesRemainAvailable() throws Exception {
		AvailabilityFixture fixture = createFixture(StadiumStatus.ACTIVE);
		LocalDate date = future(DayOfWeek.THURSDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(10, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(10, 0), "100000.00");
		insertBooking(
				fixture.customer(), fixture.field(), date,
				LocalTime.of(7, 30), LocalTime.of(8, 30), BookingStatus.CONFIRMED);

		MvcResult result = mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andReturn();

		JsonNode slots = objectMapper.readTree(
				result.getResponse().getContentAsString(StandardCharsets.UTF_8));
		assertThat(LocalTime.parse(slots.get(0).get("startTime").asText())).isEqualTo("06:00");
		assertThat(LocalTime.parse(slots.get(1).get("startTime").asText())).isEqualTo("09:00");
	}

	@Test
	void validatesDateAndMissingResources() throws Exception {
		LocalDate past = LocalDate.now(ZoneOffset.UTC).minusDays(1);
		LocalDate future = LocalDate.now(ZoneOffset.UTC).plusDays(1);

		mockMvc.perform(get("/api/fields/{fieldId}/availability", 999999L)
				.param("date", past.toString()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_AVAILABILITY_DATE"));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", 999999L)
				.param("date", "20-07-2026"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", 999999L))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", 999999L)
				.param("date", future.toString()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
	}

	@Test
	void migrationCreatesBookingConstraintsAndAvailabilityIndexes() {
		List<Map<String, Object>> constraints = jdbcTemplate.queryForList("""
				SELECT constraint_name
				FROM information_schema.table_constraints
				WHERE table_schema = 'public'
				  AND constraint_name IN (
				      'uk_bookings_booking_code',
				      'fk_bookings_customer',
				      'fk_bookings_field',
				      'ck_bookings_time_range',
				      'ck_bookings_status'
				  )
				""");
		List<String> indexes = jdbcTemplate.queryForList("""
				SELECT indexname
				FROM pg_indexes
				WHERE schemaname = 'public'
				  AND indexname IN (
				      'idx_bookings_field_date',
				      'idx_bookings_field_date_status_time'
				  )
				""", String.class);

		assertThat(constraints).extracting(row -> row.get("constraint_name"))
				.containsExactlyInAnyOrder(
						"uk_bookings_booking_code",
						"fk_bookings_customer",
						"fk_bookings_field",
						"ck_bookings_time_range",
						"ck_bookings_status");
		assertThat(indexes).containsExactlyInAnyOrder(
				"idx_bookings_field_date",
				"idx_bookings_field_date_status_time");
	}

	private AvailabilityFixture createFixture(StadiumStatus stadiumStatus) {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = userRepository.saveAndFlush(User.createCustomer(
				"owner-" + unique + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Test Owner"));
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"customer-" + unique + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Test Customer"));
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				"Stadium " + unique,
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				new BigDecimal("10.776889"),
				new BigDecimal("106.7008060"),
				"+84901234567",
				stadiumStatus));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Field " + unique,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				10,
				null));
		return new AvailabilityFixture(owner, customer, stadium, field);
	}

	private void configureOpenDay(
			Stadium stadium,
			LocalDate date,
			LocalTime openTime,
			LocalTime closeTime) {
		operatingHoursRepository.saveAndFlush(StadiumOperatingHours.create(
				stadium, date.getDayOfWeek(), openTime, closeTime, false));
	}

	private void createPrice(
			Field field,
			LocalDate date,
			LocalTime startTime,
			LocalTime endTime,
			String pricePerHour) {
		fieldPriceRepository.saveAndFlush(FieldPrice.create(
				field,
				date.getDayOfWeek(),
				startTime,
				endTime,
				new BigDecimal(pricePerHour),
				date.minusDays(1),
				date.plusDays(1),
				FieldPriceStatus.ACTIVE));
	}

	private long insertBooking(
			User customer,
			Field field,
			LocalDate date,
			LocalTime startTime,
			LocalTime endTime,
			BookingStatus status) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date, start_time, end_time,
				    unit_price, total_price, status, contact_name, contact_phone
				)
				VALUES (?, ?, ?, ?, ?, ?, 100000.00, 100000.00, ?, 'Test Customer', '+84901234567')
				RETURNING id
				""",
				Long.class,
				"BK" + Long.toUnsignedString(System.nanoTime()),
				customer.getId(),
				field.getId(),
				date,
				startTime,
				endTime,
				status.name());
	}

	private void updateStatus(long bookingId, BookingStatus status) {
		jdbcTemplate.update("UPDATE bookings SET status = ? WHERE id = ?", status.name(), bookingId);
	}

	private void assertSlotCount(Field field, LocalDate date, int expected) throws Exception {
		mockMvc.perform(get("/api/fields/{fieldId}/availability", field.getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(expected));
	}

	private LocalDate future(DayOfWeek dayOfWeek) {
		return LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(dayOfWeek));
	}

	private record AvailabilityFixture(User owner, User customer, Stadium stadium, Field field) {
	}
}
