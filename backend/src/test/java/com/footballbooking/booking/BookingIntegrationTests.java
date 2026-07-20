package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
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
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class BookingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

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
	private TokenService tokenService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private ExecutorService executor;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
		cleanDatabase();
	}

	@Test
	void createsBookingWithServerPriceSnapshotAndIgnoresClientTotals() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(12, 0));
		FieldPrice price = createPrice(
				fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(12, 0), "120000.00");
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		JsonNode created = createBooking(
				token,
				bookingJson(fixture.field().getId(), date, "08:00", "09:30", ",\"totalPrice\":1"),
				201);

		assertThat(created.get("bookingCode").asText()).startsWith("BK-");
		assertThat(created.get("status").asText()).isEqualTo("PENDING_CONFIRMATION");
		assertThat(created.get("unitPrice").decimalValue()).isEqualByComparingTo("120000.00");
		assertThat(created.get("totalPrice").decimalValue()).isEqualByComparingTo("180000.00");
		assertThat(created.get("contactName").asText()).isEqualTo("Test Customer");

		price.update(
				date.getDayOfWeek(),
				LocalTime.of(6, 0),
				LocalTime.of(12, 0),
				new BigDecimal("300000.00"),
				date.minusDays(1),
				date.plusDays(1),
				FieldPriceStatus.ACTIVE);
		fieldPriceRepository.saveAndFlush(price);

		mockMvc.perform(get("/api/bookings/{id}", created.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unitPrice").value(120000.00))
				.andExpect(jsonPath("$.totalPrice").value(180000.00));
	}

	@Test
	void rejectsPastOutsideHoursInactiveAndInvalidTimeRequests() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.TUESDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(12, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(12, 0), "100000.00");
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		assertCreateError(
				token,
				bookingJson(
						fixture.field().getId(),
						LocalDate.now(ZoneOffset.UTC).minusDays(1),
						"08:00", "09:00", ""),
				400,
				"INVALID_BOOKING_DATE");
		assertCreateError(
				token,
				bookingJson(fixture.field().getId(), date, "05:00", "06:00", ""),
				409,
				"OUTSIDE_OPERATING_HOURS");
		assertCreateError(
				token,
				bookingJson(fixture.field().getId(), date, "09:00", "08:00", ""),
				400,
				"INVALID_BOOKING_TIME");

		fixture.field().changeStatus(FieldStatus.INACTIVE);
		fieldRepository.saveAndFlush(fixture.field());
		assertCreateError(
				token,
				bookingJson(fixture.field().getId(), date, "08:00", "09:00", ""),
				409,
				"FIELD_NOT_AVAILABLE");
	}

	@Test
	void rechecksAvailabilityReturns409AndReleasesSlotAfterCancellation() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(12, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(12, 0), "100000.00");
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		JsonNode first = createBooking(
				token,
				bookingJson(fixture.field().getId(), date, "08:00", "09:00", ""),
				201);
		assertCreateError(
				token,
				bookingJson(fixture.field().getId(), date, "08:30", "09:30", ""),
				409,
				"BOOKING_CONFLICT");

		JsonNode adjacent = createBooking(
				token,
				bookingJson(fixture.field().getId(), date, "09:00", "10:00", ""),
				201);
		assertThat(adjacent.get("bookingCode").asText())
				.isNotEqualTo(first.get("bookingCode").asText());

		mockMvc.perform(patch("/api/bookings/{id}/cancel", first.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		assertThat(statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(first.get("id").asLong()))
				.singleElement()
				.satisfies(change -> {
					assertThat(change.getOldStatus()).isEqualTo(BookingStatus.PENDING_CONFIRMATION);
					assertThat(change.getNewStatus()).isEqualTo(BookingStatus.CANCELLED);
				});
		createBooking(
				token,
				bookingJson(fixture.field().getId(), date, "08:00", "09:00", ""),
				201);
	}

	@Test
	void customerCanOnlyListViewAndCancelOwnBookingsAndCannotCancelCompleted() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.THURSDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(12, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(12, 0), "100000.00");
		String firstToken = tokenService.createAccessToken(fixture.firstCustomer());
		String secondToken = tokenService.createAccessToken(fixture.secondCustomer());

		JsonNode firstBooking = createBooking(
				firstToken,
				bookingJson(fixture.field().getId(), date, "08:00", "09:00", ""),
				201);
		JsonNode secondBooking = createBooking(
				secondToken,
				bookingJson(fixture.field().getId(), date, "09:00", "10:00", ""),
				201);

		mockMvc.perform(get("/api/bookings/me").header("Authorization", bearer(firstToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(firstBooking.get("id").asLong()));
		mockMvc.perform(get("/api/bookings/{id}", secondBooking.get("id").asLong())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/bookings/{id}/cancel", secondBooking.get("id").asLong())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isNotFound());

		jdbcTemplate.update(
				"UPDATE bookings SET status = 'COMPLETED' WHERE id = ?",
				firstBooking.get("id").asLong());
		mockMvc.perform(patch("/api/bookings/{id}/cancel", firstBooking.get("id").asLong())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_CANNOT_BE_CANCELLED"));
	}

	@Test
	void concurrentRequestsForTheSameSlotCreateAtMostOneBooking() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.FRIDAY);
		configureOpenDay(fixture.stadium(), date, LocalTime.of(6, 0), LocalTime.of(12, 0));
		createPrice(fixture.field(), date, LocalTime.of(6, 0), LocalTime.of(12, 0), "100000.00");
		String token = tokenService.createAccessToken(fixture.firstCustomer());
		String payload = bookingJson(fixture.field().getId(), date, "08:00", "09:00", "");
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> request = () -> performConcurrentCreate(ready, start, token, payload);

		List<Future<Integer>> futures = List.of(executor.submit(request), executor.submit(request));
		ready.await();
		start.countDown();
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> future : futures) {
			statuses.add(future.get());
		}

		assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(new HashSet<>(bookingRepository.findAll().stream()
				.map(booking -> booking.getBookingCode())
				.toList())).hasSize(1);
	}

	@Test
	void bookingApisRequireAuthenticationAndCustomerRole() throws Exception {
		BookingFixture fixture = createFixture();
		fixture.owner().changeRole(UserRole.OWNER);
		userRepository.saveAndFlush(fixture.owner());
		String ownerToken = tokenService.createAccessToken(fixture.owner());

		mockMvc.perform(get("/api/bookings/me"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/bookings/me").header("Authorization", bearer(ownerToken)))
				.andExpect(status().isForbidden());
	}

	private void cleanDatabase() {
		statusHistoryRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldPriceRepository.deleteAllInBatch();
		operatingHoursRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private BookingFixture createFixture() {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + unique + "@example.com", "Test Owner");
		User firstCustomer = createUser("first-" + unique + "@example.com", "First Customer");
		User secondCustomer = createUser("second-" + unique + "@example.com", "Second Customer");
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
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Field " + unique,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				10,
				null));
		return new BookingFixture(owner, firstCustomer, secondCustomer, stadium, field);
	}

	private User createUser(String email, String fullName) {
		return userRepository.saveAndFlush(User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				fullName));
	}

	private void configureOpenDay(
			Stadium stadium,
			LocalDate date,
			LocalTime openTime,
			LocalTime closeTime) {
		operatingHoursRepository.saveAndFlush(StadiumOperatingHours.create(
				stadium, date.getDayOfWeek(), openTime, closeTime, false));
	}

	private FieldPrice createPrice(
			Field field,
			LocalDate date,
			LocalTime startTime,
			LocalTime endTime,
			String pricePerHour) {
		return fieldPriceRepository.saveAndFlush(FieldPrice.create(
				field,
				date.getDayOfWeek(),
				startTime,
				endTime,
				new BigDecimal(pricePerHour),
				date.minusDays(1),
				date.plusDays(1),
				FieldPriceStatus.ACTIVE));
	}

	private JsonNode createBooking(String token, String payload, int expectedStatus) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().is(expectedStatus))
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	private void assertCreateError(
			String token,
			String payload,
			int expectedStatus,
			String expectedCode) throws Exception {
		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().is(expectedStatus))
				.andExpect(jsonPath("$.code").value(expectedCode));
	}

	private int performConcurrentCreate(
			CountDownLatch ready,
			CountDownLatch start,
			String token,
			String payload) throws Exception {
		ready.countDown();
		start.await();
		return mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andReturn()
				.getResponse()
				.getStatus();
	}

	private String bookingJson(
			Long fieldId,
			LocalDate date,
			String startTime,
			String endTime,
			String additionalProperties) {
		return """
				{
				  "fieldId":%d,
				  "bookingDate":"%s",
				  "startTime":"%s",
				  "endTime":"%s",
				  "contactName":"  Test   Customer  ",
				  "contactPhone":"+84901234567",
				  "notes":"Friendly match"%s
				}
				""".formatted(fieldId, date, startTime, endTime, additionalProperties);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private LocalDate future(DayOfWeek dayOfWeek) {
		return LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(dayOfWeek));
	}

	private record BookingFixture(
			User owner,
			User firstCustomer,
			User secondCustomer,
			Stadium stadium,
			Field field) {
	}
}
