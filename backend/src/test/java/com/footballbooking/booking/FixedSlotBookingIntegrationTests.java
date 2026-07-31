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
import java.util.List;
import java.util.Set;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.BookingPricingMode;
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
		assertThat(bookingRepository.findById(created.get("id").asLong()))
				.get()
				.satisfies(booking -> {
					assertThat(booking.getPricingMode()).isEqualTo(BookingPricingMode.FIXED_SLOT);
					assertThat(booking.getStartTime()).isEqualTo(LocalTime.of(6, 0));
					assertThat(booking.getEndTime()).isEqualTo(LocalTime.of(7, 30));
					assertThat(booking.getFixedSlotPrice()).isEqualByComparingTo("300000.00");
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

		plan.getTemplates().get(0).changePrice(new BigDecimal("999999"));
		templateRepository.saveAndFlush(plan.getTemplates().get(0));
		mockMvc.perform(get("/api/bookings/{id}", created.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fixedSlotPrice").value(300000))
				.andExpect(jsonPath("$.totalPrice").value(300000));

		create(token, fixture.field().getId(), date, blockedSlotId, 409);

		mockMvc.perform(patch("/api/bookings/{id}/cancel", created.get("id").asLong())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("AVAILABLE"));

		create(token, fixture.field().getId(), date, availableSlotId, 201);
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
				new BigDecimal("10.776889"),
				new BigDecimal("106.7008060"),
				"+84901234567",
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Field " + unique,
				FieldType.FIVE_A_SIDE,
				null,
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
