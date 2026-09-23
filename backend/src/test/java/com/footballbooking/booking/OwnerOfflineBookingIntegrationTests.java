package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.booking.application.BookingCreatedEvent;
import com.footballbooking.booking.application.OnlineBookingCancellationPolicyGate;
import com.footballbooking.booking.domain.CancellationPolicySnapshot;
import com.footballbooking.booking.domain.CancellationPolicyTierSnapshot;
import com.footballbooking.booking.domain.ProvenancedCancellationPolicySnapshot;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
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
@Import(OwnerOfflineBookingIntegrationTests.TestSupportConfiguration.class)
class OwnerOfflineBookingIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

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
	void ownerCreatePersistsAuthoritativeBookingPaymentOccupancyAndAudit() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long slotId = plan.getTemplates().getFirst().getId();

		JsonNode created = createOffline(
				fixture.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
				date, slotId, tamperedOfflineJson(
						fixture.field().getId(), fixture.customer().getId(), date, slotId), 201);

		long bookingId = created.get("id").asLong();
		assertThat(created.get("status").asText()).isEqualTo("CONFIRMED");
		assertThat(created.get("source").asText()).isEqualTo("OFFLINE_BOOKING");
		assertThat(created.get("customerId").asLong()).isEqualTo(fixture.customer().getId());
		assertThat(created.get("totalPrice").decimalValue()).isEqualByComparingTo("300000");
		assertThat(created.get("grossAmount").decimalValue()).isEqualByComparingTo("300000");
		assertThat(created.get("startTime").asText()).isEqualTo("06:00:00");
		assertThat(created.get("endTime").asText()).isEqualTo("07:30:00");
		assertThat(created.get("expiresAt").isNull()).isTrue();

		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM payments
				WHERE booking_id = ? AND amount = 300000 AND method = 'CASH'
				  AND status = 'UNPAID' AND provider IS NULL AND paid_at IS NULL
				""", Long.class, bookingId)).isOne();
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM field_slot_occupancies
				WHERE source_type = 'OFFLINE_BOOKING' AND released_at IS NULL
				  AND field_id = ? AND booking_date = ? AND slot_template_id = ?
				""", Long.class, fixture.field().getId(), date, slotId)).isOne();
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM booking_status_history
				WHERE booking_id = ? AND old_status IS NULL
				  AND new_status = 'CONFIRMED' AND changed_by = ?
				  AND actor_type = 'OWNER'
				  AND transition_source = 'OWNER_OFFLINE_BOOKING_CREATE'
				  AND correlation_id IS NOT NULL
				  AND reason = 'OWNER_OFFLINE_BOOKING_CREATED_PAYMENT_UNPAID_CASH_OCCUPANCY_RESERVED'
				""", Long.class, bookingId, fixture.owner().getId())).isOne();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM refunds", Long.class)).isZero();

		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("BOOKED"));

		long paymentId = jdbcTemplate.queryForObject(
				"SELECT id FROM payments WHERE booking_id = ?", Long.class, bookingId);
		mockMvc.perform(post("/api/payments")
				.header("Authorization", bearer(fixture.customerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"bookingId":%d,"method":"CASH"}
						""".formatted(bookingId)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CASH_PAYMENT_OWNER_ONLY"));
		assertThat(jdbcTemplate.queryForObject(
				"SELECT status FROM payments WHERE id = ?", String.class, paymentId))
				.isEqualTo("UNPAID");
	}

	@Test
	void customerAndForeignOwnerCannotCreateAndTemplateMustBelongToOwnedField() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.TUESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long slotId = plan.getTemplates().getFirst().getId();
		Fixture foreign = createFixture();
		FieldSlotPlan foreignPlan = createPublishedPlan(foreign.field(), date);

		createOffline(
				fixture.customerToken(), fixture.field().getId(), fixture.customer().getId(),
				date, slotId, offlineJson(
						fixture.field().getId(), fixture.customer().getId(), date, slotId), 403);
		createOffline(
				foreign.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
				date, slotId, offlineJson(
						fixture.field().getId(), fixture.customer().getId(), date, slotId), 404);
		createOffline(
				fixture.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
				date, foreignPlan.getTemplates().getFirst().getId(), offlineJson(
						fixture.field().getId(), fixture.customer().getId(), date,
						foreignPlan.getTemplates().getFirst().getId()), 404);

		assertGraphCounts(0, 0, 0, 0);
	}

	@Test
	void onlineAndOfflineSameSlotRaceHasExactlyOneAtomicWinner() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long slotId = plan.getTemplates().getFirst().getId();
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		Callable<Integer> online = () -> raceRequest(ready, start, () -> mockMvc.perform(
				post("/api/bookings")
						.header("Authorization", bearer(fixture.customerToken()))
						.header("Idempotency-Key", UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content(onlineJson(fixture.field().getId(), date, slotId)))
				.andReturn().getResponse().getStatus());
		Callable<Integer> offline = () -> raceRequest(ready, start, () -> mockMvc.perform(
				post("/api/owner/bookings")
						.header("Authorization", bearer(fixture.ownerToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(offlineJson(
								fixture.field().getId(), fixture.customer().getId(), date, slotId)))
				.andReturn().getResponse().getStatus());

		Future<Integer> onlineResult = executor.submit(online);
		Future<Integer> offlineResult = executor.submit(offline);
		ready.await();
		start.countDown();

		assertThat(List.of(onlineResult.get(), offlineResult.get()))
				.containsExactlyInAnyOrder(201, 409);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings", Long.class)).isOne();
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL
				""", Long.class)).isOne();
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM payments WHERE method = 'CASH' AND status = 'UNPAID'
				""", Long.class)).isBetween(0L, 1L);
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM payments payment
				LEFT JOIN bookings booking ON booking.id = payment.booking_id
				WHERE booking.id IS NULL
				""", Long.class)).isZero();
	}

	@Test
	void blockFullDayClosureAndQuarantineCannotBeBypassed() throws Exception {
		Fixture fixture = createFixture();
		LocalDate blockDate = future(DayOfWeek.THURSDAY);
		LocalDate closureDate = blockDate.plusWeeks(1);
		LocalDate quarantineDate = blockDate.plusWeeks(2);
		FieldSlotPlan blockPlan = createPublishedPlan(fixture.field(), blockDate);
		FieldSlotPlan closurePlan = createPublishedPlan(fixture.field(), closureDate);
		FieldSlotPlan quarantinePlan = createPublishedPlan(fixture.field(), quarantineDate);

		createOverride(fixture, blockDate, """
				{"scope":"SLOT","slotTemplateId":%d,"availabilityStatus":"BLOCKED","reason":"Blocked"}
				""".formatted(blockPlan.getTemplates().getFirst().getId()));
		createOverride(fixture, closureDate, """
				{"scope":"FULL_DAY","availabilityStatus":"CLOSED","reason":"Closed"}
				""");
		insertQuarantine(fixture, quarantineDate);

		assertConflict(fixture, blockDate, blockPlan.getTemplates().getFirst().getId());
		assertConflict(fixture, closureDate, closurePlan.getTemplates().getFirst().getId());
		assertConflict(fixture, quarantineDate, quarantinePlan.getTemplates().getFirst().getId());
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM bookings WHERE occupancy_source_type = 'OFFLINE_BOOKING'
				""", Long.class)).isZero();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM payments", Long.class)).isZero();
	}

	@Test
	void paymentFailureAndPostOccupancyFailureRollbackEverything() throws Exception {
		Fixture fixture = createFixture();
		LocalDate paymentFailureDate = future(DayOfWeek.FRIDAY);
		FieldSlotPlan paymentFailurePlan = createPublishedPlan(fixture.field(), paymentFailureDate);
		installPaymentFailureTrigger();
		try {
			createOffline(
					fixture.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
					paymentFailureDate, paymentFailurePlan.getTemplates().getFirst().getId(),
					offlineJson(
							fixture.field().getId(), fixture.customer().getId(), paymentFailureDate,
							paymentFailurePlan.getTemplates().getFirst().getId()), 500);
		}
		finally {
			dropPaymentFailureTrigger();
		}
		assertGraphCounts(0, 0, 0, 0);

		LocalDate postOccupancyDate = paymentFailureDate.plusWeeks(1);
		FieldSlotPlan postOccupancyPlan = createPublishedPlan(fixture.field(), postOccupancyDate);
		failOnceAfterBookingCreated.arm();
		createOffline(
				fixture.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
				postOccupancyDate, postOccupancyPlan.getTemplates().getFirst().getId(),
				offlineJson(
						fixture.field().getId(), fixture.customer().getId(), postOccupancyDate,
						postOccupancyPlan.getTemplates().getFirst().getId()), 500);
		assertGraphCounts(0, 0, 0, 0);
	}

	private JsonNode createOffline(
			String token,
			Long fieldId,
			Long customerId,
			LocalDate date,
			long slotId,
			String body,
			int expectedStatus) throws Exception {
		String response = mockMvc.perform(post("/api/owner/bookings")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body))
				.andExpect(status().is(expectedStatus))
				.andReturn().getResponse().getContentAsString();
		return response.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(response);
	}

	private void assertConflict(Fixture fixture, LocalDate date, long slotId) throws Exception {
		createOffline(
				fixture.ownerToken(), fixture.field().getId(), fixture.customer().getId(),
				date, slotId,
				offlineJson(fixture.field().getId(), fixture.customer().getId(), date, slotId),
				409);
	}

	private void createOverride(Fixture fixture, LocalDate date, String body) throws Exception {
		mockMvc.perform(post("/api/owner/fields/{fieldId}/slot-overrides", fixture.field().getId())
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body.substring(0, body.length() - 1).replaceFirst("}$", ",\"specificDate\":\"" + date + "\"}")))
				.andExpect(status().isCreated());
	}

	private String offlineJson(Long fieldId, Long customerId, LocalDate date, long slotId) {
		return """
				{
				  "customerId":%d,
				  "fieldId":%d,
				  "bookingDate":"%s",
				  "slotTemplateId":%d,
				  "contactName":"Walk-in Customer",
				  "contactPhone":"+84901234567",
				  "notes":"Cash at venue"
				}
				""".formatted(customerId, fieldId, date, slotId);
	}

	private String tamperedOfflineJson(Long fieldId, Long customerId, LocalDate date, long slotId) {
		return offlineJson(fieldId, customerId, date, slotId).replace(
				"\"notes\":\"Cash at venue\"",
				"\"notes\":\"Cash at venue\",\"totalPrice\":1,\"status\":\"PAID\","
						+ "\"source\":\"ONLINE_BOOKING\",\"startAt\":\"2099-01-01T00:00:00Z\"");
	}

	private String onlineJson(Long fieldId, LocalDate date, long slotId) {
		return """
				{
				  "fieldId":%d,
				  "bookingDate":"%s",
				  "slotTemplateId":%d,
				  "contactName":"Online Customer",
				  "contactPhone":"+84901234567"
				}
				""".formatted(fieldId, date, slotId);
	}

	private FieldSlotPlan createPublishedPlan(Field field, LocalDate date) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field,
				"S1-08 fixed plan " + date,
				90,
				0,
				LocalTime.of(6, 0),
				LocalTime.of(12, 0),
				date.minusDays(1),
				date.plusDays(2));
		plan.replaceDays(Set.of(date.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(6, 0), new BigDecimal("300000"), true, 0),
				new TemplateDefinition(LocalTime.of(7, 30), new BigDecimal("350000"), true, 1)));
		plan.publish();
		return planRepository.saveAndFlush(plan);
	}

	private Fixture createFixture() {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = User.createCustomer(
				"owner-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Owner");
		owner.changeRole(UserRole.OWNER);
		owner = userRepository.saveAndFlush(owner);
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"customer-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Customer"));
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner, "Stadium " + unique, null, "123 Nguyen Hue", "Ben Nghe",
				"District 1", "Ho Chi Minh City", "+84901234567", StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium, "Field " + unique, FieldType.FIVE_A_SIDE, null, null));
		return new Fixture(
				owner, customer, field,
				tokenService.createAccessToken(owner),
				tokenService.createAccessToken(customer));
	}

	private void insertQuarantine(Fixture fixture, LocalDate date) {
		Field field = fixture.field();
		Booking legacy = bookingRepository.saveAndFlush(Booking.createLegacySnapshot(
				"BK-L-" + Long.toUnsignedString(System.nanoTime()),
				fixture.customer(), field, date, LocalTime.of(6, 0), LocalTime.of(7, 30),
				new BigDecimal("300000"), new BigDecimal("300000"), Instant.now(),
				"Legacy customer", "+84901234567", null));
		UUID occupancyId = UUID.randomUUID();
		UUID caseId = UUID.randomUUID();
		Instant startAt = date.atStartOfDay(com.footballbooking.booking.domain.BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant endAt = date.plusDays(1).atStartOfDay(com.footballbooking.booking.domain.BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> {
			jdbcTemplate.update("""
					INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
					VALUES (?, ?, now()) ON CONFLICT DO NOTHING
					""", field.getId(), date);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					  id, field_id, booking_date, start_at, end_at, source_type,
					  source_id, created_at, created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, 'LEGACY_QUARANTINE', ?, now(), 'MIGRATION', ?)
					""", occupancyId, field.getId(), date,
					Timestamp.from(startAt), Timestamp.from(endAt), caseId, UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_cases (
					  id, occupancy_id, field_id, booking_date, case_kind, review_reference, created_at)
					VALUES (?, ?, ?, ?, 'UNKNOWN_RANGE', ?, now())
					""", caseId, occupancyId, field.getId(), date, "S1-08-" + caseId);
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
					VALUES (?, ?, now())
					""", caseId, legacy.getId());
		});
	}

	private void installPaymentFailureTrigger() {
		jdbcTemplate.execute("""
				CREATE OR REPLACE FUNCTION s1_08_fail_payment_insert() RETURNS trigger
				LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'S1-08 payment failure'; END $$
				""");
		jdbcTemplate.execute("""
				CREATE TRIGGER s1_08_fail_payment_insert
				BEFORE INSERT ON payments FOR EACH ROW EXECUTE FUNCTION s1_08_fail_payment_insert()
				""");
	}

	private void dropPaymentFailureTrigger() {
		jdbcTemplate.execute("DROP TRIGGER IF EXISTS s1_08_fail_payment_insert ON payments");
		jdbcTemplate.execute("DROP FUNCTION IF EXISTS s1_08_fail_payment_insert()");
	}

	private void assertGraphCounts(long bookings, long payments, long occupancies, long histories) {
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM bookings", Long.class))
				.isEqualTo(bookings);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM payments", Long.class))
				.isEqualTo(payments);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM field_slot_occupancies", Long.class))
				.isEqualTo(occupancies);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM booking_status_history", Long.class))
				.isEqualTo(histories);
	}

	private int raceRequest(
			CountDownLatch ready,
			CountDownLatch start,
			ThrowingIntSupplier request) throws Exception {
		ready.countDown();
		start.await();
		return request.getAsInt();
	}

	private LocalDate future(DayOfWeek day) {
		return LocalDate.now(ZoneOffset.UTC).plusWeeks(2)
				.with(TemporalAdjusters.nextOrSame(day));
	}

	private void cleanDatabase() {
		dropPaymentFailureTrigger();
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(
			User owner,
			User customer,
			Field field,
			String ownerToken,
			String customerToken) {
	}

	@FunctionalInterface
	private interface ThrowingIntSupplier {
		int getAsInt() throws Exception;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class TestSupportConfiguration {

		@Bean
		@Primary
		OnlineBookingCancellationPolicyGate validOnlineBookingPolicyGate() {
			return stadium -> ProvenancedCancellationPolicySnapshot.nativeSnapshot(
					new CancellationPolicySnapshot(
							1, 7001L, 1L,
							List.of(
									CancellationPolicyTierSnapshot.of(1440, new BigDecimal("100")),
									CancellationPolicyTierSnapshot.of(0, BigDecimal.ZERO))));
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
				throw new IllegalStateException("S1-08 simulated post-occupancy failure");
			}
		}
	}
}
