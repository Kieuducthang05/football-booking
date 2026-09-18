package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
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
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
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
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class OnlineBookingCancellationPolicyGateIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository historyRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@BeforeEach
	void setUp() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@AfterEach
	void tearDown() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void productionCreateFailsClosedWhenNoAuthoritativeCancellationPolicyExists()
			throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
		long slotId = createPublishedPlan(fixture.field(), date).getTemplates().getFirst().getId();

		mockMvc.perform(post("/api/bookings")
				.header("Authorization", "Bearer " + tokenService.createAccessToken(fixture.customer()))
				.header("Idempotency-Key", UUID.randomUUID())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "fieldId":%d,
						  "bookingDate":"%s",
						  "slotTemplateId":%d,
						  "contactName":"Policy Gate Customer",
						  "contactPhone":"+84901234567"
						}
						""".formatted(fixture.field().getId(), date, slotId)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CANCELLATION_POLICY_REQUIRED"));

		assertThat(bookingRepository.count()).isZero();
		assertThat(historyRepository.findAll()).isEmpty();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT count(*) FROM field_slot_occupancies",
				Long.class)).isZero();
	}

	private FieldSlotPlan createPublishedPlan(Field field, LocalDate date) {
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field, "Policy gate plan", 90, 0,
				LocalTime.of(6, 0), LocalTime.of(12, 0),
				date.minusDays(1), date.plusDays(30));
		plan.replaceDays(Set.of(date.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(6, 0), new BigDecimal("300000"), true, 0)));
		plan.publish();
		return planRepository.saveAndFlush(plan);
	}

	private Fixture createFixture() {
		String unique = Long.toUnsignedString(System.nanoTime());
		User owner = userRepository.saveAndFlush(User.createCustomer(
				"policy-owner-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Policy Owner"));
		User customer = userRepository.saveAndFlush(User.createCustomer(
				"policy-customer-" + unique + "@example.com", null,
				passwordEncoder.encode("StrongPass123"), "Policy Customer"));
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner, "Policy Stadium " + unique, null,
				"123 Nguyen Hue", "Ben Nghe", "District 1", "Ho Chi Minh City",
				"+84901234567", StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium, "Policy Field " + unique, FieldType.FIVE_A_SIDE, null, null));
		return new Fixture(customer, field);
	}

	private record Fixture(User customer, Field field) {
	}
}
