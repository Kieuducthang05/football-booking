package com.footballbooking.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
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
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void returnsEveryFixedSlotWithPriceStatusAndBookedSlot() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.MONDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long firstSlotId = plan.getTemplates().get(0).getId();
		long secondSlotId = plan.getTemplates().get(1).getId();
		insertFixedBooking(fixture.customer(), fixture.field(), date, firstSlotId);

		FieldSlotOverride maintenance = overrideRepository.saveAndFlush(FieldSlotOverride.create(
				fixture.field(),
				date,
				SlotOverrideScope.SLOT,
				plan.getTemplates().get(1),
				SlotAvailabilityStatus.MAINTENANCE,
				new BigDecimal("450000"),
				"Annual maintenance"));
		linkFixedOverrideOccupancy(maintenance, plan, date, OccupancySourceType.OWNER_BLOCK);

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
	void restrictiveLegacyOverrideWithoutCanonicalOccupancyDoesNotBlockTheSlot() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.WEDNESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		long secondSlotId = plan.getTemplates().get(1).getId();
		overrideRepository.saveAndFlush(FieldSlotOverride.create(
				fixture.field(),
				date,
				SlotOverrideScope.SLOT,
				plan.getTemplates().get(1),
				SlotAvailabilityStatus.MAINTENANCE,
				new BigDecimal("450000"),
				"Legacy override without canonical occupancy"));

		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.field().getId())
				.param("date", date.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[1].slotTemplateId").value(secondSlotId))
				.andExpect(jsonPath("$[1].status").value("AVAILABLE"))
				.andExpect(jsonPath("$[1].priceAmount").value(450000))
				.andExpect(jsonPath("$[2].status").value("BLOCKED"));
	}

	@Test
	void fullDayOverrideTakesPriorityAndDatesWithoutAPlanReturnNoSlots() throws Exception {
		Fixture fixture = createFixture();
		LocalDate date = future(DayOfWeek.TUESDAY);
		FieldSlotPlan plan = createPublishedPlan(fixture.field(), date);
		FieldSlotOverride closure = overrideRepository.saveAndFlush(FieldSlotOverride.create(
				fixture.field(),
				date,
				SlotOverrideScope.FULL_DAY,
				null,
				SlotAvailabilityStatus.CLOSED,
				null,
				"Private event"));
		linkFullDayOverrideOccupancy(closure, date);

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
		long planId = jdbcTemplate.queryForObject("""
				SELECT slot_plan_id FROM field_slot_templates WHERE id = ?
				""", Long.class, slotTemplateId);
		BookingTemporalSnapshot.ResolvedInterval interval =
				BookingTemporalSnapshot.resolveFixedSlotInterval(
						date, LocalTime.of(6, 0), LocalTime.of(7, 30));
		Instant createdAt = Instant.now().minusSeconds(60);
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			long bookingId = jdbcTemplate.queryForObject("""
					INSERT INTO bookings (
					    booking_code, customer_id, field_id, booking_date, start_time, end_time,
					    unit_price, total_price, pricing_mode, slot_template_id,
					    slot_duration_minutes, fixed_slot_price, status,
					    contact_name, contact_phone, booking_price_amount, gross_amount,
					    snapshot_currency, financial_snapshot_provenance,
					    cancellation_policy_snapshot_provenance, start_at, end_at,
					    temporal_snapshot_provenance, created_at, updated_at)
					VALUES (?, ?, ?, ?, '06:00', '07:30', 300000, 300000, 'FIXED_SLOT', ?,
					        90, 300000, 'PENDING_CONFIRMATION', 'Test Customer', '+84901234567',
					        300000, 300000, 'VND', 'NATIVE', 'LEGACY_UNKNOWN', ?, ?, 'NATIVE', ?, ?)
					RETURNING id
					""", Long.class,
					"BK-" + Long.toUnsignedString(System.nanoTime()), customer.getId(),
					field.getId(), date, slotTemplateId,
					Timestamp.from(interval.startAt()), Timestamp.from(interval.endAt()),
					Timestamp.from(createdAt), Timestamp.from(createdAt));
			jdbcTemplate.update("""
					INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
					VALUES (?, ?, ?) ON CONFLICT DO NOTHING
					""", field.getId(), date, Timestamp.from(createdAt));
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, slot_plan_id, slot_template_id,
					    start_at, end_at, source_type, source_id, created_at,
					    created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, ?, ?, 'LEGACY_BOOKING', ?, ?, 'MIGRATION', ?)
					""", occupancyId, field.getId(), date, planId, slotTemplateId,
					Timestamp.from(interval.startAt()), Timestamp.from(interval.endAt()),
					sourceId, Timestamp.from(createdAt), UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO occupancy_source_generations (
					    occupancy_id, source_id, source_type, generation_number,
					    booking_id, created_at)
					VALUES (?, ?, 'LEGACY_BOOKING', 1, ?, ?)
					""", occupancyId, sourceId, bookingId, Timestamp.from(createdAt));
			jdbcTemplate.update("""
					UPDATE bookings
					SET occupancy_id = ?, occupancy_source_id = ?,
					    occupancy_source_type = 'LEGACY_BOOKING'
					WHERE id = ?
					""", occupancyId, sourceId, bookingId);
		});
	}

	private void linkFixedOverrideOccupancy(
			FieldSlotOverride override,
			FieldSlotPlan plan,
			LocalDate date,
			OccupancySourceType sourceType) {
		FieldSlotTemplate template = override.getSlotTemplate();
		BookingTemporalSnapshot.ResolvedInterval interval =
				BookingTemporalSnapshot.resolveFixedSlotInterval(
						date, template.getStartTime(), template.getEndTime());
		linkOverrideOccupancy(
				override, date, plan.getId(), template.getId(), interval.startAt(), interval.endAt(),
				sourceType);
	}

	private void linkFullDayOverrideOccupancy(FieldSlotOverride override, LocalDate date) {
		Instant startAt = date.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant endAt = date.plusDays(1)
				.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		linkOverrideOccupancy(
				override, date, null, null, startAt, endAt, OccupancySourceType.CLOSURE);
	}

	private void linkOverrideOccupancy(
			FieldSlotOverride override,
			LocalDate date,
			Long planId,
			Long templateId,
			Instant startAt,
			Instant endAt,
			OccupancySourceType sourceType) {
		Instant createdAt = Instant.now().minusSeconds(60);
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			jdbcTemplate.update("""
					INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
					VALUES (?, ?, ?) ON CONFLICT DO NOTHING
					""", override.getField().getId(), date, Timestamp.from(createdAt));
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, slot_plan_id, slot_template_id,
					    start_at, end_at, source_type, source_id, created_at,
					    created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYSTEM', ?)
					""", occupancyId, override.getField().getId(), date, planId, templateId,
					Timestamp.from(startAt), Timestamp.from(endAt), sourceType.name(), sourceId,
					Timestamp.from(createdAt), UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO occupancy_source_generations (
					    occupancy_id, source_id, source_type, generation_number,
					    field_slot_override_id, created_at)
					VALUES (?, ?, ?, 1, ?, ?)
					""", occupancyId, sourceId, sourceType.name(), override.getId(),
					Timestamp.from(createdAt));
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), override.getId());
		});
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
