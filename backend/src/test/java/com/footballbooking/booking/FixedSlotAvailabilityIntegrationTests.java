package com.footballbooking.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlan.TemplateDefinition;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
class FixedSlotAvailabilityIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private FieldSlotOverrideRepository overrideRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private FieldSlotPlanRepository planRepository;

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
		overrideRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		planRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void returnsEveryFixedSlotWithPriceStatusAndBookedSlot() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long firstSlotId = plan.getTemplates().get(0).getId();
		long secondSlotId = plan.getTemplates().get(1).getId();
		insertFixedBooking(fixture.customer(), fixture.field(), date, firstSlotId);

		overrideRepository.saveAndFlush(FieldSlotOverride.create(
				fixture.field(),
				date,
				SlotOverrideScope.SLOT,
				plan.getTemplates().get(1),
				SlotAvailabilityStatus.MAINTENANCE,
				new BigDecimal("450000"),
				"Annual maintenance"));

		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].slotTemplateId").value(firstSlotId))
				.andExpect(jsonPath("$[0].status").value("BOOKED"))
				.andExpect(jsonPath("$[0].durationMinutes").value(90))
				.andExpect(jsonPath("$[1].slotTemplateId").value(secondSlotId))
				.andExpect(jsonPath("$[1].status").value("MAINTENANCE"))
				.andExpect(jsonPath("$[1].priceAmount").value(450000))
				.andExpect(jsonPath("$[2].status").value("BLOCKED"));
	}

	@Test
	void fullDayOverrideTakesPriorityAndDatesWithoutAPlanReturnNoSlots() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.TUESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		overrideRepository.saveAndFlush(FieldSlotOverride.create(
				fixture.field(),
				date,
				SlotOverrideScope.FULL_DAY,
				null,
				SlotAvailabilityStatus.CLOSED,
				null,
				"Private event"));

		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].status").value("CLOSED"))
				.andExpect(jsonPath("$[1].status").value("CLOSED"))
				.andExpect(jsonPath("$[2].status").value("CLOSED"));

		LocalDate anotherDay = date.with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", anotherDay.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		org.assertj.core.api.Assertions.assertThat(plan.getStatus().name()).isEqualTo("PUBLISHED");
	}

	@Test
	void stadiumAvailabilityGroupsShiftsBeforeReturningOnlyAvailableFields() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.THURSDAY);
		Field secondField = fieldRepository.saveAndFlush(Field.create(
				fixture.field().getStadium(),
				"Field B",
				FieldType.SEVEN_A_SIDE,
				null,
				null));
		FieldSlotPlan firstPlan = createPublishedPlan(fixture.field(), date);
		FieldSlotPlan secondPlan = createPublishedPlan(secondField, date);
		long occupiedTemplateId = firstPlan.getTemplates().getFirst().getId();
		long availableTemplateId = secondPlan.getTemplates().getFirst().getId();
		insertFixedBooking(fixture.customer(), fixture.field(), date, occupiedTemplateId);

		mockMvc.perform(get("/api/stadiums/{stadiumId}/availability", fixture.field().getStadium().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].startTime").value("06:00:00"))
				.andExpect(jsonPath("$[0].availableFields.length()").value(1))
				.andExpect(jsonPath("$[0].availableFields[0].fieldId").value(secondField.getId()))
				.andExpect(jsonPath("$[0].availableFields[0].slotTemplateId").value(availableTemplateId))
				.andExpect(jsonPath("$[0].availableFields[0].priceAmount").value(300000))
				.andExpect(jsonPath("$[1].availableFields.length()").value(2))
				.andExpect(jsonPath("$[2].availableFields.length()").value(0));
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

	private void insertFixedBooking(
			User customer,
			Field field,
			LocalDate date,
			long slotTemplateId) {
		jdbcTemplate.update("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date, start_time, end_time,
				    unit_price, total_price, pricing_mode, slot_template_id,
				    slot_duration_minutes, fixed_slot_price, status, contact_name, contact_phone
				)
				VALUES (?, ?, ?, ?, '06:00', '07:30', 300000, 300000, 'FIXED_SLOT', ?,
				        90, 300000, 'PENDING_CONFIRMATION', 'Test Customer', '+84901234567')
				""",
				"BK-" + Long.toUnsignedString(System.nanoTime()),
				customer.getId(),
				field.getId(),
				date,
				slotTemplateId);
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
		return new Fixture(customer, field);
	}

	private LocalDate future(DayOfWeek day) {
		return LocalDate.now(ZoneOffset.UTC)
				.plusWeeks(1)
				.with(TemporalAdjusters.nextOrSame(day));
	}

	private record Fixture(User customer, Field field) {
	}
}
