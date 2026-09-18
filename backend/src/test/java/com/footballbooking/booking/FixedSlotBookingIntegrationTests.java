package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.BookingPricingMode;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.booking.domain.CancellationPolicySnapshot;
import com.footballbooking.booking.domain.CancellationPolicyTierSnapshot;
import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.booking.domain.SnapshotProvenance;
import com.footballbooking.booking.application.OnlineBookingCancellationPolicyGate;
import com.footballbooking.booking.application.BookingCreatedEvent;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedSlotBookingIntegrationTests.ValidPolicyConfiguration.class)
class FixedSlotBookingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private DataSource dataSource;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private BookingStatusHistoryRepository historyRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private PaymentRepository paymentRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private FieldSlotOverrideRepository overrideRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

	@Autowired
	private FieldSlotTemplateRepository templateRepository;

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
	private PlatformTransactionManager transactionManager;

	@Autowired
	private FailOnceAfterBookingCreated failOnceAfterBookingCreated;

	private ExecutorService executor;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		executor = Executors.newFixedThreadPool(2);
	}

	@AfterEach
	void tearDown() {
		if (executor != null) {
			executor.shutdownNow();
		}
		cleanDatabase();
	}

	@Test
	void createsAtomicFixedSlotSnapshotAndRejectsBlockedSlot() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long availableSlotId = plan.getTemplates().get(0).getId();
		long blockedSlotId = plan.getTemplates().get(2).getId();
		String token = tokenService.createAccessToken(fixture.customer());
		Instant expectedStartAt = date.atTime(6, 0)
				.atZone(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant expectedEndAt = date.atTime(7, 30)
				.atZone(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "fieldId":%d,
						  "bookingDate":"%s",
						  "startTime":"06:00:00",
						  "endTime":"07:30:00",
						  "contactName":"Test Customer",
						  "contactPhone":"+84901234567"
						}
						""".formatted(fixture.field().getId(), date)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.validationErrors.slotTemplateId").exists());

		JsonNode created = create(token, fixture.field().getId(), date, availableSlotId, 201);
		assertThat(created.get("pricingMode").asText()).isEqualTo("FIXED_SLOT");
		assertThat(created.get("slotTemplateId").asLong()).isEqualTo(availableSlotId);
		assertThat(created.get("durationMinutes").asInt()).isEqualTo(90);
		assertThat(created.get("fixedSlotPrice").decimalValue()).isEqualByComparingTo("300000.00");
		assertThat(created.get("totalPrice").decimalValue()).isEqualByComparingTo("300000.00");
		assertThat(created.get("bookingPrice").decimalValue()).isEqualByComparingTo("300000");
		assertThat(created.get("grossAmount").decimalValue()).isEqualByComparingTo("300000");
		assertThat(created.get("currency").asText()).isEqualTo("VND");
		assertThat(created.get("financialSnapshotProvenance").asText()).isEqualTo("NATIVE");
		assertThat(Instant.parse(created.get("startAt").asText())).isEqualTo(expectedStartAt);
		assertThat(Instant.parse(created.get("endAt").asText())).isEqualTo(expectedEndAt);
		assertThat(created.get("temporalSnapshotProvenance").asText()).isEqualTo("NATIVE");
		Instant createdAt = Instant.parse(created.get("createdAt").asText());
		assertThat(Instant.parse(created.get("expiresAt").asText()))
				.isEqualTo(createdAt.plusSeconds(600));
		assertThat(created.get("cancellationPolicySnapshotProvenance").asText())
				.isEqualTo("NATIVE");
		assertThat(created.get("cancellationPolicySnapshot").isNull()).isFalse();
		assertThat(created.get("status").asText()).isEqualTo("PENDING_PAYMENT");
		assertThat(bookingRepository.findById(created.get("id").asLong()))
				.get()
				.satisfies(booking -> {
					assertThat(booking.getPricingMode()).isEqualTo(BookingPricingMode.FIXED_SLOT);
					assertThat(booking.getStartTime()).isEqualTo(LocalTime.of(6, 0));
					assertThat(booking.getEndTime()).isEqualTo(LocalTime.of(7, 30));
					assertThat(booking.getStartAt()).isEqualTo(expectedStartAt);
					assertThat(booking.getEndAt()).isEqualTo(expectedEndAt);
					assertThat(booking.getExpiresAt()).isEqualTo(booking.getCreatedAt().plusSeconds(600));
					assertThat(booking.getFixedSlotPrice()).isEqualByComparingTo("300000.00");
					assertThat(booking.getFinancialSnapshot().getGrossAmount())
							.isEqualByComparingTo("300000");
					assertThat(booking.getFinancialSnapshotProvenance())
							.isEqualTo(SnapshotProvenance.NATIVE);
					assertThat(booking.getCancellationPolicySnapshotProvenance())
							.isEqualTo(SnapshotProvenance.NATIVE);
					assertThat(booking.getOccupancyReference()).isNotNull();
					assertThat(booking.getCreateCommandKey()).isNotNull();
				});
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(
				created.get("id").asLong()))
				.singleElement()
				.satisfies(history -> {
					assertThat(history.getOldStatus()).isEqualTo(
							com.footballbooking.booking.domain.BookingStatus.PENDING_CONFIRMATION);
					assertThat(history.getNewStatus()).isEqualTo(
							com.footballbooking.booking.domain.BookingStatus.PENDING_PAYMENT);
					assertThat(history.getReason()).isEqualTo("ONLINE_BOOKING_CREATED");
				});
		assertThat(notificationRepository.findAll())
				.singleElement()
				.satisfies(notification -> {
					assertThat(notification.getUser().getId()).isEqualTo(fixture.owner().getId());
					assertThat(notification.getType()).isEqualTo(NotificationType.BOOKING_CREATED);
					assertThat(notification.getReferenceId()).isEqualTo(created.get("id").asLong());
				});

		mockMvc.perform(post("/api/payments")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "bookingId":%d,
						  "method":"VNPAY",
						  "amount":1
						}
						""".formatted(created.get("id").asLong())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amount").value(300000))
				.andExpect(jsonPath("$.status").value("PENDING"));

		plan.getTemplates().get(0).changeStartTime(LocalTime.of(6, 15));
		plan.getTemplates().get(0).changePrice(new BigDecimal("999999"));
		templateRepository.saveAndFlush(plan.getTemplates().get(0));
		mockMvc.perform(get("/api/bookings/{id}", created.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fixedSlotPrice").value(300000))
				.andExpect(jsonPath("$.totalPrice").value(300000))
				.andExpect(jsonPath("$.bookingPrice").value(300000))
				.andExpect(jsonPath("$.grossAmount").value(300000))
				.andExpect(jsonPath("$.startAt").value(expectedStartAt.toString()))
				.andExpect(jsonPath("$.endAt").value(expectedEndAt.toString()));

		try (var connection = dataSource.getConnection();
				var statement = connection.createStatement()) {
			statement.execute("SET TIME ZONE 'America/New_York'");
			try (var result = statement.executeQuery(
					"SELECT start_at, end_at FROM bookings WHERE id = " + created.get("id").asLong())) {
				assertThat(result.next()).isTrue();
				assertThat(result.getTimestamp(1).toInstant()).isEqualTo(expectedStartAt);
				assertThat(result.getTimestamp(2).toInstant()).isEqualTo(expectedEndAt);
			}
		}

		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE bookings SET gross_amount = 999999 WHERE id = ?",
				created.get("id").asLong()))
				.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE bookings SET start_at = start_at + INTERVAL '1 minute' WHERE id = ?",
				created.get("id").asLong()))
				.isInstanceOf(DataIntegrityViolationException.class);

		create(token, fixture.field().getId(), date, blockedSlotId, 409);

		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("BOOKED"));
	}

	@Test
	void futurePolicySourceCanPersistAndReadACompleteImmutableSnapshot() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		var template = plan.getTemplates().getFirst();
		CancellationPolicySnapshot policy = new CancellationPolicySnapshot(
				1,
				7001L,
				4L,
				List.of(
						CancellationPolicyTierSnapshot.of(1440, new BigDecimal("100")),
						CancellationPolicyTierSnapshot.of(0, new BigDecimal("25"))));
		Booking booking = bookingRepository.saveAndFlush(Booking.createFixedSlotWithPolicySnapshot(
				"BK-POLICY-" + Long.toUnsignedString(System.nanoTime()),
				fixture.customer(),
				fixture.field(),
				date,
				template,
				template.getStartTime(),
				template.getEndTime(),
				plan.getDurationMinutes(),
				template.getPriceAmount(),
				ProvenancedCancellationPolicySnapshot.nativeSnapshot(policy),
				Instant.now(),
				fixture.customer().getFullName(),
				"+84901234567",
				null));
		String token = tokenService.createAccessToken(fixture.customer());

		mockMvc.perform(get("/api/bookings/{id}", booking.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cancellationPolicySnapshotProvenance").value("NATIVE"))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.schemaVersion").value(1))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.policyId").value(7001))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(4))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.tiers.length()").value(2))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.tiers[0].cutoffMinutes").value(1440))
				.andExpect(jsonPath("$.cancellationPolicySnapshot.tiers[1].refundPercentage").value(25));

		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM booking_cancellation_policy_snapshot_tiers WHERE booking_id = ?",
				Long.class,
				booking.getId())).isEqualTo(2L);
		assertThatThrownBy(() -> jdbcTemplate.update("""
				UPDATE booking_cancellation_policy_snapshot_tiers
				SET refund_percentage = 0
				WHERE booking_id = ? AND tier_order = 0
				""", booking.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void concurrentFixedSlotRequestsCreateOnlyOneBookingAndAdjacentSlotRemainsAvailable()
			throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.FRIDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long firstSlotId = plan.getTemplates().get(0).getId();
		long adjacentSlotId = plan.getTemplates().get(1).getId();
		String token = tokenService.createAccessToken(fixture.customer());
		String payload = bookingJson(fixture.field().getId(), date, firstSlotId);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Integer> task = () -> {
			ready.countDown();
			start.await();
			return mockMvc.perform(post("/api/bookings")
					.header("Authorization", bearer(token))
					.header("Idempotency-Key", UUID.randomUUID())
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andReturn().getResponse().getStatus();
		};

		List<Future<Integer>> futures = List.of(executor.submit(task), executor.submit(task));
		ready.await();
		start.countDown();
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> future : futures) {
			statuses.add(future.get());
		}

		assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(historyRepository.findAll()).hasSize(1);
		create(token, fixture.field().getId(), date, adjacentSlotId, 201);
		assertThat(bookingRepository.count()).isEqualTo(2);
	}

	@Test
	void overlappingConfiguredRangesAllowExactlyOneAtomicReservation() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.SATURDAY);
		FieldSlotPlan plan = createOverlappingPublishedPlan(fixture.field(), date);
		String token = tokenService.createAccessToken(fixture.customer());
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		List<Long> slotIds = plan.getTemplates().stream().map(template -> template.getId()).toList();
		List<Callable<Integer>> tasks = slotIds.stream().map(slotId -> (Callable<Integer>) () -> {
			ready.countDown();
			start.await();
			return mockMvc.perform(post("/api/bookings")
					.header("Authorization", bearer(token))
					.header("Idempotency-Key", UUID.randomUUID())
					.contentType(MediaType.APPLICATION_JSON)
					.content(bookingJson(fixture.field().getId(), date, slotId)))
					.andReturn().getResponse().getStatus();
		}).toList();

		List<Future<Integer>> futures = tasks.stream().map(executor::submit).toList();
		ready.await();
		start.countDown();
		List<Integer> statuses = new ArrayList<>();
		for (Future<Integer> future : futures) {
			statuses.add(future.get());
		}

		assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(historyRepository.findAll()).hasSize(1);
		assertThat(notificationRepository.findAll()).hasSize(1);
		assertThat(activeOnlineOccupancyCount()).isEqualTo(1L);
	}

	@Test
	void failureAfterOccupancyMutationRollsBackEverythingAndDoesNotConsumeKey() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.SUNDAY);
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();
		String token = tokenService.createAccessToken(fixture.customer());
		UUID commandKey = UUID.randomUUID();
		String payload = bookingJson(fixture.field().getId(), date, slotId);
		failOnceAfterBookingCreated.arm();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isInternalServerError());

		assertThat(bookingRepository.count()).isZero();
		assertThat(historyRepository.findAll()).isEmpty();
		assertThat(notificationRepository.findAll()).isEmpty();
		assertThat(activeOnlineOccupancyCount()).isZero();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated());
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(activeOnlineOccupancyCount()).isEqualTo(1L);
	}

	@Test
	void committedReplayReturnsSameBookingWithoutDuplicatingAtomicEffects() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();
		String token = tokenService.createAccessToken(fixture.customer());
		UUID commandKey = UUID.randomUUID();
		String payload = bookingJson(fixture.field().getId(), date, slotId);

		JsonNode first = objectMapper.readTree(mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString());
		JsonNode replay = objectMapper.readTree(mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString());
		JsonNode normalizedReplay = objectMapper.readTree(mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload.replace("Test Customer", "  Test   Customer  ")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString());

		assertThat(replay.get("id").asLong()).isEqualTo(first.get("id").asLong());
		assertThat(normalizedReplay.get("id").asLong()).isEqualTo(first.get("id").asLong());
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(historyRepository.findAll()).hasSize(1);
		assertThat(notificationRepository.findAll()).hasSize(1);
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM field_slot_occupancies
				WHERE source_type = 'ONLINE_BOOKING' AND released_at IS NULL
				""", Long.class)).isEqualTo(1L);
	}

	@Test
	void concurrentSameKeySameIntentReturnsOneCreatedOneReplayForSameBooking()
			throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.TUESDAY);
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();
		String token = tokenService.createAccessToken(fixture.customer());
		UUID commandKey = UUID.randomUUID();
		String payload = bookingJson(fixture.field().getId(), date, slotId);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		Callable<HttpResult> task = () -> {
			ready.countDown();
			start.await();
			var response = mockMvc.perform(post("/api/bookings")
					.header("Authorization", bearer(token))
					.header("Idempotency-Key", commandKey)
					.contentType(MediaType.APPLICATION_JSON)
					.content(payload))
					.andReturn().getResponse();
			return new HttpResult(
					response.getStatus(),
					objectMapper.readTree(response.getContentAsString()).get("id").asLong());
		};

		List<Future<HttpResult>> futures = List.of(executor.submit(task), executor.submit(task));
		ready.await();
		start.countDown();
		List<HttpResult> results = new ArrayList<>();
		for (Future<HttpResult> future : futures) {
			results.add(future.get());
		}

		assertThat(results).extracting(HttpResult::status)
				.containsExactlyInAnyOrder(201, 200);
		assertThat(results).extracting(HttpResult::bookingId).containsOnly(
				results.getFirst().bookingId());
		assertThat(bookingRepository.count()).isEqualTo(1);
		assertThat(historyRepository.findAll()).hasSize(1);
		assertThat(notificationRepository.findAll()).hasSize(1);
	}

	@Test
	void rejectsMissingMalformedAndMismatchedIdempotencyKeys() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();
		String token = tokenService.createAccessToken(fixture.customer());
		String payload = bookingJson(fixture.field().getId(), date, slotId);

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", "not-a-uuid")
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));

		UUID commandKey = UUID.randomUUID();
		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload.replace("Test Customer", "Different Customer")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSE_CONFLICT"));
		assertThat(bookingRepository.count()).isEqualTo(1);
	}

	@Test
	void commandKeyScopeIsPerCustomerAndNeverReplaysAnotherCustomersBooking()
			throws Exception {
		Fixture fixture = createFixture();
		String unique = Long.toUnsignedString(System.nanoTime());
		User secondCustomer = userRepository.saveAndFlush(User.createCustomer(
				"second-customer-" + unique + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Second Customer"));
		LocalDate date = future(DayOfWeek.FRIDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		UUID sharedCommandKey = UUID.randomUUID();

		JsonNode first = createWithKey(
				tokenService.createAccessToken(fixture.customer()), sharedCommandKey,
				fixture.field().getId(), date, plan.getTemplates().get(0).getId(), 201);
		JsonNode second = createWithKey(
				tokenService.createAccessToken(secondCustomer), sharedCommandKey,
				fixture.field().getId(), date, plan.getTemplates().get(1).getId(), 201);

		assertThat(second.get("id").asLong()).isNotEqualTo(first.get("id").asLong());
		assertThat(bookingRepository.count()).isEqualTo(2);
		assertThat(activeOnlineOccupancyCount()).isEqualTo(2L);
	}

	@Test
	void rejectsTemplateOwnedByAnotherField() throws Exception {
		Fixture requested = createFixture();
		Fixture foreign = createFixture();
		LocalDate date = future(DayOfWeek.THURSDAY);
		createPublishedPlan(requested.field(), date);
		long foreignTemplateId = createPublishedPlan(foreign.field(), date)
				.getTemplates().getFirst().getId();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(tokenService.createAccessToken(requested.customer())))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingJson(requested.field().getId(), date, foreignTemplateId)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("SLOT_NOT_FOUND"));

		assertThat(bookingRepository.count()).isZero();
		assertThat(activeOnlineOccupancyCount()).isZero();
	}

	@Test
	void canonicalBlockClosureAndLegacyQuarantineAllRejectOnlineReserve() throws Exception {
		Fixture blocked = createFixture();
		LocalDate blockedDate = future(DayOfWeek.MONDAY);
		FieldSlotPlan blockedPlan = createPublishedPlan(blocked.field(), blockedDate);
		long blockedSlotId = blockedPlan.getTemplates().getFirst().getId();
		linkOverrideProtection(
				blocked.field(), blockedDate, blockedPlan, blockedSlotId,
				SlotOverrideScope.SLOT, SlotAvailabilityStatus.BLOCKED,
				OccupancySourceType.OWNER_BLOCK);
		assertRejectedByCanonicalProtection(blocked, blockedDate, blockedSlotId);

		Fixture closed = createFixture();
		LocalDate closedDate = future(DayOfWeek.TUESDAY);
		FieldSlotPlan closedPlan = createPublishedPlan(closed.field(), closedDate);
		long closedSlotId = closedPlan.getTemplates().getFirst().getId();
		linkOverrideProtection(
				closed.field(), closedDate, closedPlan, null,
				SlotOverrideScope.FULL_DAY, SlotAvailabilityStatus.CLOSED,
				OccupancySourceType.CLOSURE);
		assertRejectedByCanonicalProtection(closed, closedDate, closedSlotId);

		Fixture quarantined = createFixture();
		LocalDate quarantineDate = future(DayOfWeek.WEDNESDAY);
		FieldSlotPlan quarantinePlan = createPublishedPlan(quarantined.field(), quarantineDate);
		long quarantineSlotId = quarantinePlan.getTemplates().getFirst().getId();
		linkLegacyQuarantine(quarantined, quarantineDate);
		long bookingCountBeforeRequest = bookingRepository.count();
		assertRejectedByCanonicalProtection(quarantined, quarantineDate, quarantineSlotId);
		assertThat(bookingRepository.count()).isEqualTo(bookingCountBeforeRequest);

		assertThat(historyRepository.findAll()).isEmpty();
		assertThat(activeOnlineOccupancyCount()).isZero();
	}

	private JsonNode create(
			String token,
			Long fieldId,
			LocalDate date,
			long slotId,
			int expectedStatus) throws Exception {
		String body = mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingJson(fieldId, date, slotId)))
				.andExpect(status().is(expectedStatus))
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(body);
	}

	private JsonNode createWithKey(
			String token,
			UUID commandKey,
			Long fieldId,
			LocalDate date,
			long slotId,
			int expectedStatus) throws Exception {
		String body = mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
				.header("Idempotency-Key", commandKey)
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingJson(fieldId, date, slotId)))
				.andExpect(status().is(expectedStatus))
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(body);
	}

	private String bookingJson(Long fieldId, LocalDate date, long slotId) {
		return """
				{
				  "fieldId":%d,
				  "bookingDate":"%s",
				  "slotTemplateId":%d,
				  "startTime":"23:00:00",
				  "endTime":"23:30:00",
				  "pricePerHour":1,
				  "totalPrice":1,
				  "status":"CONFIRMED",
				  "contactName":"Test Customer",
				  "contactPhone":"+84901234567",
				  "notes":"Fixed slot"
				}
				""".formatted(fieldId, date, slotId);
	}

	private FieldSlotPlan createPublishedPlan(Field field, LocalDate date) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field,
				"Fixed plan",
				90,
				0,
				LocalTime.of(6, 0),
				LocalTime.of(12, 0),
				date.minusDays(1),
				date.plusDays(30));
		plan.replaceDays(Set.of(date.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(6, 0), new BigDecimal("300000"), true, 0),
				new TemplateDefinition(LocalTime.of(7, 30), new BigDecimal("350000"), true, 1),
				new TemplateDefinition(LocalTime.of(9, 0), new BigDecimal("400000"), false, 2)));
		plan.publish();
		return planRepository.saveAndFlush(plan);
	}

	private FieldSlotPlan createOverlappingPublishedPlan(Field field, LocalDate date) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field,
				"Overlapping plan",
				120,
				0,
				LocalTime.of(18, 0),
				LocalTime.of(22, 0),
				date.minusDays(1),
				date.plusDays(30));
		plan.replaceDays(Set.of(date.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(18, 0), new BigDecimal("300000"), true, 0),
				new TemplateDefinition(LocalTime.of(19, 0), new BigDecimal("350000"), true, 1)));
		plan.publish();
		return planRepository.saveAndFlush(plan);
	}

	private void assertRejectedByCanonicalProtection(
			Fixture fixture,
			LocalDate date,
			long slotId) throws Exception {
		mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(tokenService.createAccessToken(fixture.customer())))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content(bookingJson(fixture.field().getId(), date, slotId)))
				.andExpect(status().isConflict());
	}

	private void linkOverrideProtection(
			Field field,
			LocalDate date,
			FieldSlotPlan plan,
			Long templateId,
			SlotOverrideScope scope,
			SlotAvailabilityStatus availabilityStatus,
			OccupancySourceType sourceType) {
		var template = templateId == null
				? null
				: plan.getTemplates().stream()
						.filter(candidate -> candidate.getId().equals(templateId))
						.findFirst().orElseThrow();
		FieldSlotOverride override = overrideRepository.saveAndFlush(FieldSlotOverride.create(
				field, date, scope, template, availabilityStatus, null, "S1-06 protection"));
		Instant startAt = template == null
				? date.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant()
				: date.atTime(template.getStartTime())
						.atZone(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant endAt = template == null
				? date.plusDays(1).atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant()
				: date.atTime(template.getEndTime())
						.atZone(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> {
			insertOccupancyDay(field.getId(), date);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, slot_plan_id, slot_template_id,
					    start_at, end_at, source_type, source_id, created_at,
					    created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYSTEM', ?)
					""", occupancyId, field.getId(), date,
					template == null ? null : plan.getId(), templateId,
					Timestamp.from(startAt), Timestamp.from(endAt), sourceType.name(), sourceId,
					Timestamp.from(Instant.now()), UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO occupancy_source_generations (
					    occupancy_id, source_id, source_type, generation_number,
					    field_slot_override_id, created_at)
					VALUES (?, ?, ?, 1, ?, ?)
					""", occupancyId, sourceId, sourceType.name(), override.getId(),
					Timestamp.from(Instant.now()));
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), override.getId());
		});
	}

	private void linkLegacyQuarantine(Fixture fixture, LocalDate date) {
		Booking legacy = bookingRepository.saveAndFlush(Booking.createLegacySnapshot(
				"BK-LEGACY-" + Long.toUnsignedString(System.nanoTime()),
				fixture.customer(), fixture.field(), date,
				LocalTime.of(18, 0), LocalTime.of(19, 0),
				new BigDecimal("100000"), new BigDecimal("100000"),
				Instant.now(), "Legacy Customer", "+84909999999", null));
		UUID caseId = UUID.randomUUID();
		UUID occupancyId = UUID.randomUUID();
		Instant startAt = date.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant endAt = date.plusDays(1).atStartOfDay(
				BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> {
			insertOccupancyDay(fixture.field().getId(), date);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, start_at, end_at, source_type,
					    source_id, created_at, created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, 'LEGACY_QUARANTINE', ?, ?, 'MIGRATION', ?)
					""", occupancyId, fixture.field().getId(), date,
					Timestamp.from(startAt), Timestamp.from(endAt), caseId,
					Timestamp.from(Instant.now()), UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_cases (
					    id, occupancy_id, field_id, booking_date, case_kind,
					    review_reference, created_at)
					VALUES (?, ?, ?, ?, 'UNKNOWN_RANGE', ?, ?)
					""", caseId, occupancyId, fixture.field().getId(), date,
					"S1-06-" + caseId, Timestamp.from(Instant.now()));
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
					VALUES (?, ?, ?)
					""", caseId, legacy.getId(), Timestamp.from(Instant.now()));
		});
	}

	private void insertOccupancyDay(Long fieldId, LocalDate date) {
		jdbcTemplate.update("""
				INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
				VALUES (?, ?, ?) ON CONFLICT DO NOTHING
				""", fieldId, date, Timestamp.from(Instant.now()));
	}

	private long activeOnlineOccupancyCount() {
		return jdbcTemplate.queryForObject("""
				SELECT count(*) FROM field_slot_occupancies
				WHERE source_type = 'ONLINE_BOOKING' AND released_at IS NULL
				""", Long.class);
	}

	private Fixture createFixture() {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = userRepository.saveAndFlush(User.createCustomer(
				"owner-" + unique + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Owner"));
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"customer-" + unique + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				"Customer"));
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
				null,
				null));
		return new Fixture(owner, customer, field);
	}

	private void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	private LocalDate future(DayOfWeek day) {
		return LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(day));
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(User owner, User customer, Field field) {
	}

	private record HttpResult(int status, long bookingId) {
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class ValidPolicyConfiguration {

		@Bean
		@Primary
		OnlineBookingCancellationPolicyGate validOnlineBookingPolicyGate() {
			return stadium -> ProvenancedCancellationPolicySnapshot.nativeSnapshot(
					new CancellationPolicySnapshot(
							1,
							7001L,
							1L,
							List.of(
									CancellationPolicyTierSnapshot.of(
											1440, new BigDecimal("100")),
									CancellationPolicyTierSnapshot.of(
											0, BigDecimal.ZERO))));
		}

		@Bean
		FailOnceAfterBookingCreated failOnceAfterBookingCreated() {
			return new FailOnceAfterBookingCreated();
		}
	}

	static class FailOnceAfterBookingCreated {
		private final AtomicBoolean armed = new AtomicBoolean();

		void arm() {
			armed.set(true);
		}

		@EventListener
		public void failAfterOccupancyMutation(BookingCreatedEvent ignored) {
			if (armed.compareAndSet(true, false)) {
				throw new IllegalStateException("S1-06 simulated post-occupancy failure");
			}
		}
	}
}
