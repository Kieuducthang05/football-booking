package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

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
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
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
	void createsFixedSlotSnapshotRejectsBlockedAndCancellationReopensSlot() throws Exception {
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
				.isEqualTo("LEGACY_UNKNOWN");
		assertThat(created.get("cancellationPolicySnapshot").isNull()).isTrue();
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
							.isEqualTo(SnapshotProvenance.LEGACY_UNKNOWN);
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

		mockMvc.perform(patch("/api/bookings/{id}/cancel", created.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.cancelledAt").isNotEmpty())
				.andExpect(jsonPath("$.completedAt").doesNotExist());
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("AVAILABLE"));

		create(token, fixture.field().getId(), date, availableSlotId, 201);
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
		create(token, fixture.field().getId(), date, adjacentSlotId, 201);
		assertThat(bookingRepository.count()).isEqualTo(2);
	}

	private JsonNode create(
			String token,
			Long fieldId,
			LocalDate date,
			long slotId,
			int expectedStatus) throws Exception {
		String body = mockMvc.perform(post("/api/bookings")
				.header("Authorization", bearer(token))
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
		paymentRepository.deleteAllInBatch();
		notificationRepository.deleteAllInBatch();
		historyRepository.deleteAllInBatch();
		overrideRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		planRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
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
}
