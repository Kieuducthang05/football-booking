package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.UUID;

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
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingPricingMode;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.booking.domain.SnapshotProvenance;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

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

	@BeforeEach
	void setUp() {
		cleanDatabase();
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void legacyBookingWithoutSlotRemainsReadableFromStoredSnapshots() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = LocalDate.now(ZoneOffset.UTC).plusDays(5);
		Booking legacy = createLegacyBooking(
				fixture.firstCustomer(),
				fixture.field(),
				date,
				LocalTime.of(8, 15),
				LocalTime.of(9, 45),
				"120000.00",
				"180000.00");
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		mockMvc.perform(get("/api/bookings/{id}", legacy.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.pricingMode").value("HOURLY_LEGACY"))
				.andExpect(jsonPath("$.slotTemplateId").doesNotExist())
				.andExpect(jsonPath("$.durationMinutes").doesNotExist())
				.andExpect(jsonPath("$.fixedSlotPrice").doesNotExist())
				.andExpect(jsonPath("$.startTime").value("08:15:00"))
				.andExpect(jsonPath("$.endTime").value("09:45:00"))
				.andExpect(jsonPath("$.unitPrice").value(120000))
				.andExpect(jsonPath("$.totalPrice").value(180000))
				.andExpect(jsonPath("$.bookingPrice").value(180000))
				.andExpect(jsonPath("$.grossAmount").value(180000))
				.andExpect(jsonPath("$.currency").value("VND"))
				.andExpect(jsonPath("$.financialSnapshotProvenance").value("LEGACY_EXACT"))
				.andExpect(jsonPath("$.cancellationPolicySnapshotProvenance")
						.value("LEGACY_UNKNOWN"))
				.andExpect(jsonPath("$.cancellationPolicySnapshot").doesNotExist());

		mockMvc.perform(get("/api/bookings/me")
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(legacy.getId()));

		assertThat(bookingRepository.findById(legacy.getId()))
				.get()
				.satisfies(stored -> {
					assertThat(stored.getPricingMode()).isEqualTo(BookingPricingMode.HOURLY_LEGACY);
					assertThat(stored.getSlotTemplate()).isNull();
					assertThat(stored.getTotalPrice()).isEqualByComparingTo("180000.00");
					assertThat(stored.getFinancialSnapshot().getGrossAmount())
							.isEqualByComparingTo("180000");
					assertThat(stored.getFinancialSnapshotProvenance())
							.isEqualTo(SnapshotProvenance.LEGACY_EXACT);
					assertThat(stored.getCancellationPolicySnapshotProvenance())
							.isEqualTo(SnapshotProvenance.LEGACY_UNKNOWN);
				});
	}

	@Test
	void createApiRejectsLegacyTimesWhenSlotTemplateIdIsMissing() throws Exception {
		BookingFixture fixture = createFixture();
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "fieldId":%d,
						  "bookingDate":"%s",
						  "startTime":"08:00:00",
						  "endTime":"09:00:00",
						  "pricePerHour":1,
						  "totalPrice":1,
						  "contactName":"Test Customer",
						  "contactPhone":"+84901234567"
						}
						""".formatted(
								fixture.field().getId(),
								LocalDate.now(ZoneOffset.UTC).plusDays(5))))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.validationErrors.slotTemplateId").exists());

		assertThat(bookingRepository.count()).isZero();
	}

	@Test
	void customerCanOnlyCancelOwnedPendingPaymentBookingAndAuditIsComplete() throws Exception {
		BookingFixture fixture = createFixture();
		LocalDate date = LocalDate.now(ZoneOffset.UTC).plusDays(5);
		Booking first = createLegacyBooking(
				fixture.firstCustomer(), fixture.field(), date,
				LocalTime.of(8, 0), LocalTime.of(9, 0), "100000.00", "100000.00");
		Booking second = createLegacyBooking(
				fixture.secondCustomer(), fixture.field(), date,
				LocalTime.of(9, 0), LocalTime.of(10, 0), "100000.00", "100000.00");
		jdbcTemplate.update(
				"UPDATE bookings SET status = 'PENDING_PAYMENT' WHERE id IN (?, ?)",
				first.getId(), second.getId());
		String firstToken = tokenService.createAccessToken(fixture.firstCustomer());

		mockMvc.perform(get("/api/bookings/{id}", second.getId())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/bookings/{id}/cancel", second.getId())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(patch("/api/bookings/{id}/cancel", first.getId())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		Booking cancelled = bookingRepository.findById(first.getId()).orElseThrow();
		var history = statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(first.getId());
		assertThat(cancelled.getStatus()).isEqualTo(BookingStatus.CANCELLED);
		assertThat(cancelled.getCancelledAt()).isNotNull();
		assertThat(history).singleElement().satisfies(entry -> {
			assertThat(entry.getOldStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
			assertThat(entry.getNewStatus()).isEqualTo(BookingStatus.CANCELLED);
			assertThat(entry.getActorType()).isEqualTo(BookingTransitionActor.CUSTOMER);
			assertThat(entry.getChangedBy().getId()).isEqualTo(fixture.firstCustomer().getId());
			assertThat(entry.getSource()).isEqualTo(BookingTransitionSource.CUSTOMER_CANCEL);
			assertThat(entry.getReason()).isEqualTo("CUSTOMER_CANCELLED_PENDING_PAYMENT");
			assertThat(entry.getCorrelationId()).isNotBlank();
			assertThat(entry.getCreatedAt()).isEqualTo(cancelled.getCancelledAt());
		});

		Booking completed = createLegacyBooking(
				fixture.firstCustomer(), fixture.field(), date,
				LocalTime.of(10, 0), LocalTime.of(11, 0), "100000.00", "100000.00");
		jdbcTemplate.update("UPDATE bookings SET status = 'COMPLETED' WHERE id = ?", completed.getId());
		mockMvc.perform(patch("/api/bookings/{id}/cancel", completed.getId())
				.header("Authorization", bearer(firstToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_STATUS_TRANSITION_NOT_ALLOWED"));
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
		mockMvc.perform(patch("/api/bookings/{id}/cancel", 999999)
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isForbidden());
	}

	@Test
	void historyInsertFailureRollsBackBookingTransition() throws Exception {
		BookingFixture fixture = createFixture();
		Booking booking = createLegacyBooking(
				fixture.firstCustomer(),
				fixture.field(),
				LocalDate.now(ZoneOffset.UTC).plusDays(5),
				LocalTime.of(8, 0),
				LocalTime.of(9, 0),
				"100000.00",
				"100000.00");
		jdbcTemplate.update(
				"UPDATE bookings SET status = 'PENDING_PAYMENT' WHERE id = ?",
				booking.getId());
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		jdbcTemplate.execute("""
				CREATE OR REPLACE FUNCTION fail_booking_history_insert()
				RETURNS trigger LANGUAGE plpgsql AS $$
				BEGIN
				  RAISE EXCEPTION 'forced booking history failure';
				END
				$$
				""");
		jdbcTemplate.execute("""
				CREATE TRIGGER trg_test_fail_booking_history_insert
				BEFORE INSERT ON booking_status_history
				FOR EACH ROW EXECUTE FUNCTION fail_booking_history_insert()
				""");
		try {
			mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId())
					.header("Authorization", bearer(token)))
					.andExpect(status().isInternalServerError())
					.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
		}
		finally {
			jdbcTemplate.execute("""
					DROP TRIGGER IF EXISTS trg_test_fail_booking_history_insert
					ON booking_status_history
					""");
			jdbcTemplate.execute("DROP FUNCTION IF EXISTS fail_booking_history_insert()");
		}

		Booking unchanged = bookingRepository.findById(booking.getId()).orElseThrow();
		assertThat(unchanged.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		assertThat(unchanged.getCancelledAt()).isNull();
		assertThat(statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(booking.getId())).isEmpty();
	}

	@Test
	void financialOperationFailsClosedForLegacyUnknownFinancialSnapshot() throws Exception {
		BookingFixture fixture = createFixture();
		Long bookingId = jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date,
				    start_time, end_time, unit_price, total_price, status,
				    contact_name, contact_phone, pricing_mode)
				VALUES (?, ?, ?, ?, '08:00', '09:00', 100000, 100000.50,
				        'PENDING_CONFIRMATION', ?, '+84901234567', 'HOURLY_LEGACY')
				RETURNING id
				""",
				Long.class,
				"BK-UNKNOWN-" + Long.toUnsignedString(System.nanoTime()),
				fixture.firstCustomer().getId(),
				fixture.field().getId(),
				LocalDate.now(ZoneOffset.UTC).plusDays(5),
				fixture.firstCustomer().getFullName());
		String token = tokenService.createAccessToken(fixture.firstCustomer());

		mockMvc.perform(post("/api/payments")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "bookingId":%d,
						  "method":"VNPAY",
						  "amount":100000
						}
						""".formatted(bookingId)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code")
						.value("BOOKING_FINANCIAL_SNAPSHOT_REQUIRES_REVIEW"));
	}

	private void cleanDatabase() {
		jdbcTemplate.execute("""
				DROP TRIGGER IF EXISTS trg_test_fail_booking_history_insert
				ON booking_status_history
				""");
		jdbcTemplate.execute("DROP FUNCTION IF EXISTS fail_booking_history_insert()");
		statusHistoryRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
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
				"+84901234567",
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Field " + unique,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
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

	private Booking createLegacyBooking(
			User customer,
			Field field,
			LocalDate date,
			LocalTime startTime,
			LocalTime endTime,
			String unitPrice,
			String totalPrice) {
		return bookingRepository.saveAndFlush(Booking.createLegacySnapshot(
				"BK-LEGACY-" + Long.toUnsignedString(System.nanoTime()),
				customer,
				field,
				date,
				startTime,
				endTime,
				new BigDecimal(unitPrice),
				new BigDecimal(totalPrice),
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				"Historical booking"));
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record BookingFixture(
			User owner,
			User firstCustomer,
			User secondCustomer,
			Stadium stadium,
			Field field) {
	}
}
