package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.application.PaidBookingRefundRequestedEvent;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.infrastructure.BookingAvailabilityRepository;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class OwnerBookingManagementIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

	@Autowired
	private PaymentRepository paymentRepository;

	@Autowired
	private BookingAvailabilityRepository bookingAvailabilityRepository;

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
	private ApplicationEvents applicationEvents;

	private int bookingSequence;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		bookingSequence = 0;
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void ownerOnlyListsFiltersPagesAndViewsBookingsForOwnedStadiums() throws Exception {
		Fixture fixture = createFixture();
		LocalDate firstDate = LocalDate.now(ZoneOffset.UTC).plusDays(2);
		LocalDate secondDate = firstDate.plusDays(1);
		Booking first = createBooking(
				fixture.customer(), fixture.firstField(), firstDate,
				LocalTime.of(8, 0), LocalTime.of(9, 0), BookingStatus.PENDING_CONFIRMATION);
		createBooking(
				fixture.customer(), fixture.secondField(), secondDate,
				LocalTime.of(9, 0), LocalTime.of(10, 0), BookingStatus.CONFIRMED);
		Booking foreignBooking = createBooking(
				fixture.customer(), fixture.foreignField(), firstDate,
				LocalTime.of(10, 0), LocalTime.of(11, 0), BookingStatus.PENDING_CONFIRMATION);
		String ownerToken = tokenService.createAccessToken(fixture.owner());

		mockMvc.perform(get("/api/owner/bookings")
				.header("Authorization", bearer(ownerToken))
				.param("page", "0")
				.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2));

		mockMvc.perform(get("/api/owner/bookings")
				.header("Authorization", bearer(ownerToken))
				.param("stadiumId", fixture.firstStadium().getId().toString())
				.param("fieldId", fixture.firstField().getId().toString())
				.param("date", firstDate.toString())
				.param("status", "PENDING_CONFIRMATION"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(first.getId()))
				.andExpect(jsonPath("$.totalElements").value(1));

		mockMvc.perform(get("/api/owner/bookings/{id}", first.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(first.getId()));
		mockMvc.perform(get("/api/owner/bookings/{id}", foreignBooking.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	void legacyConfirmIsFailClosedAndOfflineCompletionUsesCentralGuard() throws Exception {
		Fixture fixture = createFixture();
		Booking legacy = createBooking(
				fixture.customer(), fixture.firstField(),
				LocalDate.now(ZoneOffset.UTC).plusDays(2),
				LocalTime.of(8, 0), LocalTime.of(9, 0), BookingStatus.PENDING_CONFIRMATION);
		Booking offline = createBooking(
				fixture.customer(), fixture.firstField(),
				LocalDate.now(ZoneOffset.UTC).minusDays(1),
				LocalTime.of(8, 0), LocalTime.of(9, 0), BookingStatus.CONFIRMED);
		paymentRepository.saveAndFlush(Payment.create(
				offline,
				new BigDecimal("100000.00"),
				PaymentMethod.CASH,
				"PAY-OFFLINE-COMPLETE"));
		Booking cancelled = createBooking(
				fixture.customer(), fixture.firstField(),
				LocalDate.now(ZoneOffset.UTC).plusDays(3),
				LocalTime.of(8, 0), LocalTime.of(9, 0), BookingStatus.CANCELLED);
		String ownerToken = tokenService.createAccessToken(fixture.owner());

		mockMvc.perform(patch("/api/owner/bookings/{id}/confirm", legacy.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code")
						.value("BOOKING_LEGACY_TRANSITION_UNAVAILABLE"));
		mockMvc.perform(patch("/api/owner/bookings/{id}/confirm", cancelled.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code")
						.value("BOOKING_LEGACY_TRANSITION_UNAVAILABLE"));

		mockMvc.perform(patch("/api/owner/bookings/{id}/complete", offline.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.completedAt").isNotEmpty())
				.andExpect(jsonPath("$.cancelledAt").doesNotExist());
		mockMvc.perform(patch("/api/owner/bookings/{id}/complete", cancelled.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_STATUS_TRANSITION_NOT_ALLOWED"));

		List<BookingStatusHistory> history = statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(offline.getId());
		assertThat(history).singleElement().satisfies(change -> {
			assertThat(change.getOldStatus()).isEqualTo(BookingStatus.CONFIRMED);
			assertThat(change.getNewStatus()).isEqualTo(BookingStatus.COMPLETED);
			assertThat(change.getActorType().name()).isEqualTo("OWNER");
			assertThat(change.getSource().name()).isEqualTo("OWNER_OFFLINE_COMPLETION");
			assertThat(change.getReason()).isEqualTo("OWNER_COMPLETED_OFFLINE_BOOKING");
			assertThat(change.getCorrelationId()).isNotBlank();
		});
		assertThat(bookingRepository.findById(offline.getId()).orElseThrow().getCompletedAt())
				.isEqualTo(history.getFirst().getCreatedAt());
	}

	@Test
	void legacyRejectValidatesRequestThenFailsClosedWithoutMutation() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = LocalDate.now(ZoneOffset.UTC).plusDays(2);
		LocalTime start = LocalTime.of(8, 0);
		LocalTime end = LocalTime.of(9, 0);
		Booking booking = createBooking(
				fixture.customer(), fixture.firstField(), date,
				start, end, BookingStatus.PENDING_CONFIRMATION);
		String ownerToken = tokenService.createAccessToken(fixture.owner());

		mockMvc.perform(patch("/api/owner/bookings/{id}/reject", booking.getId())
				.header("Authorization", bearer(ownerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"   \"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		assertThat(bookingAvailabilityRepository.findOccupyingIntervals(
				fixture.firstField().getId(), date, start, end)).hasSize(1);

		mockMvc.perform(patch("/api/owner/bookings/{id}/reject", booking.getId())
				.header("Authorization", bearer(ownerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"  Maintenance   issue  \"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code")
						.value("BOOKING_LEGACY_TRANSITION_UNAVAILABLE"));

		assertThat(bookingAvailabilityRepository.findOccupyingIntervals(
				fixture.firstField().getId(), date, start, end)).hasSize(1);
		List<BookingStatusHistory> history = statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(booking.getId());
		assertThat(history).isEmpty();
		assertThat(applicationEvents.stream(PaidBookingRefundRequestedEvent.class)
				.filter(event -> event.bookingId().equals(booking.getId())))
				.isEmpty();
	}

	@Test
	void ownerBookingApisRequireOwnerRoleAndStillEnforceOwnershipOnTransitions() throws Exception {
		Fixture fixture = createFixture();
		Booking foreignBooking = createBooking(
				fixture.customer(), fixture.foreignField(),
				LocalDate.now(ZoneOffset.UTC).plusDays(2),
				LocalTime.of(8, 0), LocalTime.of(9, 0), BookingStatus.PENDING_CONFIRMATION);
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String staffToken = tokenService.createAccessToken(fixture.ownerStaff());
		String ownerToken = tokenService.createAccessToken(fixture.owner());

		mockMvc.perform(get("/api/owner/bookings"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/owner/bookings")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/owner/bookings")
				.header("Authorization", bearer(staffToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/owner/bookings/{id}/confirm", foreignBooking.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isNotFound());
	}

	private void cleanDatabase() {
		statusHistoryRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private Fixture createFixture() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + suffix + "@example.com", "Owner", UserRole.OWNER);
		User foreignOwner = createUser(
				"foreign-owner-" + suffix + "@example.com", "Foreign Owner", UserRole.OWNER);
		User customer = createUser(
				"customer-" + suffix + "@example.com", "Customer", UserRole.CUSTOMER);
		User ownerStaff = createUser(
				"staff-" + suffix + "@example.com", "Owner Staff", UserRole.OWNER_STAFF);

		Stadium firstStadium = createStadium(owner, "First Stadium");
		Stadium secondStadium = createStadium(owner, "Second Stadium");
		Stadium foreignStadium = createStadium(foreignOwner, "Foreign Stadium");
		Field firstField = createField(firstStadium, "First Field");
		Field secondField = createField(secondStadium, "Second Field");
		Field foreignField = createField(foreignStadium, "Foreign Field");
		return new Fixture(
				owner, customer, ownerStaff, firstStadium,
				firstField, secondField, foreignField);
	}

	private User createUser(String email, String fullName, UserRole role) {
		User user = User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				fullName);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private Stadium createStadium(User owner, String name) {
		return stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				name,
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				"+84901234567",
				StadiumStatus.ACTIVE));
	}

	private Field createField(Stadium stadium, String name) {
		return fieldRepository.saveAndFlush(Field.create(
				stadium,
				name,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				null));
	}

	private Booking createBooking(
			User customer,
			Field field,
			LocalDate date,
			LocalTime start,
			LocalTime end,
			BookingStatus status) {
		Booking booking = Booking.createLegacySnapshot(
				"BK-T10-%04d".formatted(++bookingSequence),
				customer,
				field,
				date,
				start,
				end,
				new BigDecimal("100000.00"),
				new BigDecimal("100000.00"),
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				null);
		if (status != BookingStatus.PENDING_CONFIRMATION) {
			booking.applyGuardedTransition(status, Instant.now());
		}
		return bookingRepository.saveAndFlush(booking);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(
			User owner,
			User customer,
			User ownerStaff,
			Stadium firstStadium,
			Field firstField,
			Field secondField,
			Field foreignField) {
	}
}
