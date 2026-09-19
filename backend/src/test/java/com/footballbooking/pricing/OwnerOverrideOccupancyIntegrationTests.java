package com.footballbooking.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.application.OccupancyClaim;
import com.footballbooking.occupancy.application.OccupancyKey;
import com.footballbooking.occupancy.application.ReserveOccupancyCommand;
import com.footballbooking.occupancy.application.ReserveOccupancyWork;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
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
class OwnerOverrideOccupancyIntegrationTests extends PostgresIntegrationTest {

	private static final LocalDate BOOKING_DATE = LocalDate.of(2036, 9, 20);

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
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private UnifiedOccupancyCommandService occupancyCommandService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void blockDeleteIsAtomicIdempotentAuthorizedAndRecreatable() throws Exception {
		Fixture fixture = createFixture();
		String payload = slotPayload(fixture.templateIds().getFirst(), "BLOCKED", "Owner block");
		JsonNode created = createOverride(fixture.ownerToken(), fixture.fieldId(), payload);
		long overrideId = created.get("id").asLong();
		UUID occupancyId = currentOccupancy(overrideId);
		UUID sourceId = occupancySourceId(occupancyId);

		assertThat(activeOccupancyCount(fixture.fieldId())).isOne();
		assertThat(generationCount(overrideId)).isOne();
		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
				.header("Authorization", bearer(fixture.ownerToken()))
				.param("from", BOOKING_DATE.toString())
				.param("to", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.fieldId())
				.param("date", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("BLOCKED"));

		mockMvc.perform(put(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fixture.fieldId(), overrideId)
				.header("Authorization", bearer(fixture.foreignToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fixture.fieldId(), overrideId)
				.header("Authorization", bearer(fixture.foreignToken())))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
				.header("Authorization", bearer(fixture.foreignToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isNotFound());

		deleteOverride(fixture.ownerToken(), fixture.fieldId(), overrideId);
		deleteOverride(fixture.ownerToken(), fixture.fieldId(), overrideId);

		assertThat(jdbcTemplate.queryForObject(
				"SELECT deleted_at IS NOT NULL FROM field_slot_overrides WHERE id = ?",
				Boolean.class, overrideId)).isTrue();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT released_at IS NOT NULL FROM field_slot_occupancies WHERE id = ?",
				Boolean.class, occupancyId)).isTrue();
		assertThat(generationCount(overrideId)).isOne();
		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_slot_occupancies
				WHERE id = ? AND release_correlation_id IS NOT NULL
				  AND release_reason = 'Owner override deleted'
				""", Integer.class, occupancyId)).isOne();
		mockMvc.perform(get("/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
				.header("Authorization", bearer(fixture.ownerToken()))
				.param("from", BOOKING_DATE.toString())
				.param("to", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.fieldId())
				.param("date", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("AVAILABLE"));
		mockMvc.perform(put(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fixture.fieldId(), overrideId)
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isNotFound());

		JsonNode recreated = createOverride(fixture.ownerToken(), fixture.fieldId(), payload);
		assertThat(recreated.get("id").asLong()).isNotEqualTo(overrideId);
		assertThat(occupancySourceId(currentOccupancy(recreated.get("id").asLong())))
				.isNotEqualTo(sourceId);
		assertThat(activeOccupancyCount(fixture.fieldId())).isOne();
	}

	@Test
	void fullDayClosureProtectsEverySlotAndDeleteReopensAllSlots() throws Exception {
		Fixture fixture = createFixture();
		JsonNode closure = createOverride(
				fixture.ownerToken(), fixture.fieldId(), fullDayPayload("CLOSED", "Storm closure"));
		long overrideId = closure.get("id").asLong();
		UUID occupancyId = currentOccupancy(overrideId);

		assertThat(jdbcTemplate.queryForObject("""
				SELECT to_char(start_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI') || '/'
				       || to_char(end_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI')
				FROM field_slot_occupancies WHERE id = ?
				""", String.class, occupancyId)).isEqualTo("2036-09-19 17:00/2036-09-20 17:00");
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.fieldId())
				.param("date", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("CLOSED"))
				.andExpect(jsonPath("$[1].status").value("CLOSED"))
				.andExpect(jsonPath("$[2].status").value("CLOSED"));

		deleteOverride(fixture.ownerToken(), fixture.fieldId(), overrideId);

		assertThat(activeOccupancyCount(fixture.fieldId())).isZero();
		mockMvc.perform(get("/api/fields/{fieldId}/availability", fixture.fieldId())
				.param("date", BOOKING_DATE.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("AVAILABLE"))
				.andExpect(jsonPath("$[1].status").value("AVAILABLE"))
				.andExpect(jsonPath("$[2].status").value("AVAILABLE"));
	}

	@Test
	void closureConflictsWithBookingAndQuarantineButAllowsAdjacentSlot() throws Exception {
		Fixture fixture = createFixture();
		long bookingId = insertBooking(fixture, 0, OccupancySourceType.ONLINE_BOOKING);
		reserveBooking(fixture, bookingId, 0, OccupancySourceType.ONLINE_BOOKING);

		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(slotPayload(
						fixture.templateIds().getFirst(), "CLOSED", "Booked slot closure")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(fullDayPayload("CLOSED", "Booked day closure")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
		assertThat(activeOverrideCount(fixture.fieldId())).isZero();
		assertThat(confirmedBookingCount(bookingId)).isOne();

		JsonNode adjacent = createOverride(
				fixture.ownerToken(), fixture.fieldId(),
				slotPayload(fixture.templateIds().get(1), "CLOSED", "Adjacent closure"));
		assertThat(adjacent.get("availabilityStatus").asText()).isEqualTo("CLOSED");
		assertThat(activeOccupancyCount(fixture.fieldId())).isEqualTo(2);

		cleanDatabase();
		Fixture quarantined = createFixture();
		long legacyBookingId = insertBooking(
				quarantined, 0, OccupancySourceType.LEGACY_BOOKING);
		linkLegacyQuarantine(quarantined, legacyBookingId);
		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-overrides", quarantined.fieldId())
				.header("Authorization", bearer(quarantined.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(slotPayload(
						quarantined.templateIds().getFirst(), "CLOSED", "Quarantine conflict")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
		assertThat(activeOverrideCount(quarantined.fieldId())).isZero();
	}

	@Test
	void failedDeleteRollsBackTombstoneAndOccupancyRelease() throws Exception {
		Fixture fixture = createFixture();
		JsonNode created = createOverride(
				fixture.ownerToken(), fixture.fieldId(),
				slotPayload(fixture.templateIds().getFirst(), "MAINTENANCE", "Pitch repair"));
		long overrideId = created.get("id").asLong();
		UUID occupancyId = currentOccupancy(overrideId);
		jdbcTemplate.execute("""
				CREATE FUNCTION fail_s1_07_release() RETURNS TRIGGER LANGUAGE plpgsql AS $$
				BEGIN
				  IF OLD.released_at IS NULL AND NEW.released_at IS NOT NULL THEN
				    RAISE EXCEPTION 'injected S1-07 release failure';
				  END IF;
				  RETURN NEW;
				END;
				$$
				""");
		jdbcTemplate.execute("""
				CREATE TRIGGER trg_fail_s1_07_release
				BEFORE UPDATE ON field_slot_occupancies
				FOR EACH ROW EXECUTE FUNCTION fail_s1_07_release()
				""");
		try {
			mockMvc.perform(delete(
					"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
					fixture.fieldId(), overrideId)
					.header("Authorization", bearer(fixture.ownerToken())))
					.andExpect(status().isInternalServerError());
		}
		finally {
			jdbcTemplate.execute("DROP TRIGGER trg_fail_s1_07_release ON field_slot_occupancies");
			jdbcTemplate.execute("DROP FUNCTION fail_s1_07_release()");
		}

		assertThat(jdbcTemplate.queryForObject(
				"SELECT deleted_at IS NULL FROM field_slot_overrides WHERE id = ?",
				Boolean.class, overrideId)).isTrue();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT released_at IS NULL FROM field_slot_occupancies WHERE id = ?",
				Boolean.class, occupancyId)).isTrue();
	}

	@Test
	void updateReplaceConflictAndUpdateDeleteRaceLeaveOneCoherentState() throws Exception {
		Fixture fixture = createFixture();
		JsonNode created = createOverride(
				fixture.ownerToken(), fixture.fieldId(),
				slotPayload(fixture.templateIds().getFirst(), "BLOCKED", "Initial block"));
		long overrideId = created.get("id").asLong();
		UUID firstOccupancy = currentOccupancy(overrideId);

		String movedPayload = slotPayload(fixture.templateIds().get(1), "CLOSED", "Move closure");
		mockMvc.perform(put(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fixture.fieldId(), overrideId)
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(movedPayload))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.availabilityStatus").value("CLOSED"));
		UUID secondOccupancy = currentOccupancy(overrideId);
		assertThat(secondOccupancy).isNotEqualTo(firstOccupancy);
		assertThat(isReleased(firstOccupancy)).isTrue();
		assertThat(isReleased(secondOccupancy)).isFalse();
		assertThat(generationCount(overrideId)).isEqualTo(2);

		long bookingId = insertBooking(fixture, 2, OccupancySourceType.ONLINE_BOOKING);
		reserveBooking(fixture, bookingId, 2, OccupancySourceType.ONLINE_BOOKING);
		String conflictingPayload = slotPayload(
				fixture.templateIds().get(2), "BLOCKED", "Conflicting move");
		mockMvc.perform(put(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fixture.fieldId(), overrideId)
				.header("Authorization", bearer(fixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(conflictingPayload))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
		assertThat(currentOccupancy(overrideId)).isEqualTo(secondOccupancy);
		assertThat(isReleased(secondOccupancy)).isFalse();
		assertThat(generationCount(overrideId)).isEqualTo(2);

		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Integer> updateResult = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				return mockMvc.perform(put(
						"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
						fixture.fieldId(), overrideId)
						.header("Authorization", bearer(fixture.ownerToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(slotPayload(
								fixture.templateIds().getFirst(), "BLOCKED", "Race update")))
						.andReturn().getResponse().getStatus();
			});
			Future<Integer> deleteResult = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				return mockMvc.perform(delete(
						"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
						fixture.fieldId(), overrideId)
						.header("Authorization", bearer(fixture.ownerToken())))
						.andReturn().getResponse().getStatus();
			});
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(updateResult.get(20, TimeUnit.SECONDS)).isIn(200, 404, 409);
			assertThat(deleteResult.get(20, TimeUnit.SECONDS)).isIn(204, 409);
		}

		boolean deleted = jdbcTemplate.queryForObject(
				"SELECT deleted_at IS NOT NULL FROM field_slot_overrides WHERE id = ?",
				Boolean.class, overrideId);
		int activeOwnGenerations = jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM occupancy_source_generations generation
				JOIN field_slot_occupancies occupancy ON occupancy.id = generation.occupancy_id
				WHERE generation.field_slot_override_id = ? AND occupancy.released_at IS NULL
				""", Integer.class, overrideId);
		assertThat(activeOwnGenerations).isEqualTo(deleted ? 0 : 1);
	}

	@Test
	void fullDayClosureAndBookingRaceHasExactlyOneWinner() throws Exception {
		Fixture fixture = createFixture();
		long bookingId = insertBooking(fixture, 2, OccupancySourceType.ONLINE_BOOKING);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> booking = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				try {
					reserveBooking(fixture, bookingId, 2, OccupancySourceType.ONLINE_BOOKING);
					return true;
				}
				catch (BusinessException conflict) {
					assertThat(conflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
					return false;
				}
			});
			Future<Boolean> closure = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				int response = mockMvc.perform(post(
						"/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
						.header("Authorization", bearer(fixture.ownerToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(fullDayPayload("CLOSED", "Race closure")))
						.andReturn().getResponse().getStatus();
				assertThat(response).isIn(201, 409);
				return response == 201;
			});
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(booking.get(20, TimeUnit.SECONDS)).isNotEqualTo(
					closure.get(20, TimeUnit.SECONDS));
		}
		assertThat(activeOccupancyCount(fixture.fieldId())).isOne();
		assertThat(activeOverrideCount(fixture.fieldId())
				+ confirmedBookingCount(bookingId)).isOne();
	}

	@Test
	void blockAndBookingRaceHasExactlyOneWinnerAndLegacyRangeAlsoBlocks() throws Exception {
		Fixture fixture = createFixture();
		long bookingId = insertBooking(fixture, 0, OccupancySourceType.ONLINE_BOOKING);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> booking = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				try {
					reserveBooking(fixture, bookingId, 0, OccupancySourceType.ONLINE_BOOKING);
					return true;
				}
				catch (BusinessException conflict) {
					assertThat(conflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
					return false;
				}
			});
			Future<Boolean> block = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				int response = mockMvc.perform(post(
						"/api/owner/fields/{fieldId}/slot-overrides", fixture.fieldId())
						.header("Authorization", bearer(fixture.ownerToken()))
						.contentType(MediaType.APPLICATION_JSON)
						.content(slotPayload(
								fixture.templateIds().getFirst(), "BLOCKED", "Race block")))
						.andReturn().getResponse().getStatus();
				assertThat(response).isIn(201, 409);
				return response == 201;
			});
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(booking.get(20, TimeUnit.SECONDS)).isNotEqualTo(
					block.get(20, TimeUnit.SECONDS));
		}
		assertThat(activeOccupancyCount(fixture.fieldId())).isOne();
		assertThat(activeOverrideCount(fixture.fieldId())
				+ confirmedBookingCount(bookingId)).isOne();

		cleanDatabase();
		Fixture legacyFixture = createFixture();
		long legacyBookingId = insertBooking(
				legacyFixture, 1, OccupancySourceType.LEGACY_BOOKING);
		reserveBooking(legacyFixture, legacyBookingId, 1, OccupancySourceType.LEGACY_BOOKING);
		mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-overrides", legacyFixture.fieldId())
				.header("Authorization", bearer(legacyFixture.ownerToken()))
				.contentType(MediaType.APPLICATION_JSON)
				.content(slotPayload(
						legacyFixture.templateIds().get(1), "BLOCKED", "Legacy conflict")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
		assertThat(activeOverrideCount(legacyFixture.fieldId())).isZero();
	}

	private Fixture createFixture() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + suffix + "@example.com", UserRole.OWNER);
		User foreignOwner = createUser("foreign-" + suffix + "@example.com", UserRole.OWNER);
		User customer = createUser("customer-" + suffix + "@example.com", UserRole.CUSTOMER);
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner, "S1-07 Stadium", null, "1 Atomic Street", "Ward 1",
				"District 1", "Ho Chi Minh City", "+84901234567", StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium, "Field A", FieldType.FIVE_A_SIDE, "Natural grass", null));
		FieldSlotPlan plan = FieldSlotPlan.createDraft(
				field, "S1-07 plan", 60, 0, LocalTime.of(18, 0), LocalTime.of(21, 0),
				BOOKING_DATE.minusDays(1), BOOKING_DATE.plusDays(1));
		plan.replaceDays(Set.of(BOOKING_DATE.getDayOfWeek()));
		plan.replaceTemplates(List.of(
				new TemplateDefinition(LocalTime.of(18, 0), new BigDecimal("100000"), true, 0),
				new TemplateDefinition(LocalTime.of(19, 0), new BigDecimal("100000"), true, 1),
				new TemplateDefinition(LocalTime.of(20, 0), new BigDecimal("100000"), true, 2)));
		plan.publish();
		plan = planRepository.saveAndFlush(plan);
		return new Fixture(
				owner.getId(), customer.getId(), field.getId(),
				plan.getId(), plan.getTemplates().stream().map(template -> template.getId()).toList(),
				tokenService.createAccessToken(owner),
				tokenService.createAccessToken(foreignOwner));
	}

	private User createUser(String email, UserRole role) {
		User user = User.createCustomer(
				email, null, passwordEncoder.encode("StrongPass123"), "S1-07 User");
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private JsonNode createOverride(String token, long fieldId, String payload) throws Exception {
		return objectMapper.readTree(mockMvc.perform(post(
				"/api/owner/fields/{fieldId}/slot-overrides", fieldId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(payload))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString());
	}

	private void deleteOverride(String token, long fieldId, long overrideId) throws Exception {
		mockMvc.perform(delete(
				"/api/owner/fields/{fieldId}/slot-overrides/{overrideId}",
				fieldId, overrideId)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNoContent());
	}

	private String slotPayload(long templateId, String status, String reason) {
		return """
				{
				  "specificDate":"%s",
				  "scope":"SLOT",
				  "slotTemplateId":%d,
				  "availabilityStatus":"%s",
				  "reason":"%s"
				}
				""".formatted(BOOKING_DATE, templateId, status, reason);
	}

	private String fullDayPayload(String status, String reason) {
		return """
				{
				  "specificDate":"%s",
				  "scope":"FULL_DAY",
				  "slotTemplateId":null,
				  "availabilityStatus":"%s",
				  "reason":"%s"
				}
				""".formatted(BOOKING_DATE, status, reason);
	}

	private long insertBooking(
			Fixture fixture,
			int slotIndex,
			OccupancySourceType sourceType) {
		LocalTime startTime = LocalTime.of(18 + slotIndex, 0);
		LocalTime endTime = startTime.plusHours(1);
		var interval = BookingTemporalSnapshot.resolveFixedSlotInterval(
				BOOKING_DATE, startTime, endTime);
		boolean fixed = sourceType != OccupancySourceType.LEGACY_BOOKING;
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date,
				    start_time, end_time, unit_price, total_price, status,
				    contact_name, contact_phone, pricing_mode, slot_template_id,
				    slot_duration_minutes, fixed_slot_price,
				    booking_price_amount, gross_amount, snapshot_currency,
				    financial_snapshot_provenance, cancellation_policy_snapshot_provenance,
				    start_at, end_at, temporal_snapshot_provenance, created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, 100000, 100000, 'CANCELLED',
				        'S1-07 Customer', '+84901234567', ?, ?, ?, ?,
				        100000, 100000, 'VND', 'NATIVE', 'LEGACY_UNKNOWN',
				        ?, ?, 'NATIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
				RETURNING id
				""", Long.class,
				"BK-S107-" + UUID.randomUUID().toString().substring(0, 12),
				fixture.customerId(), fixture.fieldId(),
				BOOKING_DATE, startTime, endTime,
				fixed ? "FIXED_SLOT" : "HOURLY_LEGACY",
				fixed ? fixture.templateIds().get(slotIndex) : null,
				fixed ? 60 : null, fixed ? new BigDecimal("100000") : null,
				Timestamp.from(interval.startAt()), Timestamp.from(interval.endAt()));
	}

	private void reserveBooking(
			Fixture fixture,
			long bookingId,
			int slotIndex,
			OccupancySourceType sourceType) {
		LocalTime startTime = LocalTime.of(18 + slotIndex, 0);
		LocalTime endTime = startTime.plusHours(1);
		var interval = BookingTemporalSnapshot.resolveFixedSlotInterval(
				BOOKING_DATE, startTime, endTime);
		OccupancyClaim claim = sourceType == OccupancySourceType.LEGACY_BOOKING
				? new OccupancyClaim(
						fixture.fieldId(), BOOKING_DATE, null, null,
						interval.startAt(), interval.endAt())
				: new OccupancyClaim(
						fixture.fieldId(), BOOKING_DATE, fixture.planId(),
						fixture.templateIds().get(slotIndex), interval.startAt(), interval.endAt());
		occupancyCommandService.reserve(
				new ReserveOccupancyCommand(
						UUID.randomUUID(), UUID.randomUUID(), sourceType,
						OccupancyActorType.SYSTEM, null, UUID.randomUUID()),
				new BookingReserveWork(bookingId, claim));
	}

	private void linkLegacyQuarantine(Fixture fixture, long legacyBookingId) {
		UUID caseId = UUID.randomUUID();
		UUID occupancyId = UUID.randomUUID();
		Instant startAt = BOOKING_DATE.atStartOfDay(
				BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant endAt = BOOKING_DATE.plusDays(1).atStartOfDay(
				BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> {
			jdbcTemplate.update("""
					INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
					VALUES (?, ?, CURRENT_TIMESTAMP) ON CONFLICT DO NOTHING
					""", fixture.fieldId(), BOOKING_DATE);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, start_at, end_at, source_type,
					    source_id, created_at, created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, 'LEGACY_QUARANTINE', ?,
					        CURRENT_TIMESTAMP, 'MIGRATION', ?)
					""", occupancyId, fixture.fieldId(), BOOKING_DATE,
					Timestamp.from(startAt), Timestamp.from(endAt), caseId, UUID.randomUUID());
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_cases (
					    id, occupancy_id, field_id, booking_date, case_kind,
					    review_reference, created_at)
					VALUES (?, ?, ?, ?, 'UNKNOWN_RANGE', ?, CURRENT_TIMESTAMP)
					""", caseId, occupancyId, fixture.fieldId(), BOOKING_DATE,
					"S1-07-" + caseId);
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
					VALUES (?, ?, CURRENT_TIMESTAMP)
					""", caseId, legacyBookingId);
		});
	}

	private UUID currentOccupancy(long overrideId) {
		return jdbcTemplate.queryForObject(
				"SELECT occupancy_id FROM field_slot_overrides WHERE id = ?",
				UUID.class, overrideId);
	}

	private UUID occupancySourceId(UUID occupancyId) {
		return jdbcTemplate.queryForObject(
				"SELECT source_id FROM field_slot_occupancies WHERE id = ?",
				UUID.class, occupancyId);
	}

	private int generationCount(long overrideId) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM occupancy_source_generations
				WHERE field_slot_override_id = ?
				""", Integer.class, overrideId);
	}

	private int activeOccupancyCount(long fieldId) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_slot_occupancies
				WHERE field_id = ? AND booking_date = ? AND released_at IS NULL
				""", Integer.class, fieldId, BOOKING_DATE);
	}

	private int activeOverrideCount(long fieldId) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_slot_overrides
				WHERE field_id = ? AND deleted_at IS NULL AND occupancy_id IS NOT NULL
				""", Integer.class, fieldId);
	}

	private int confirmedBookingCount(long bookingId) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM bookings WHERE id = ? AND status = 'CONFIRMED'",
				Integer.class, bookingId);
	}

	private boolean isReleased(UUID occupancyId) {
		return jdbcTemplate.queryForObject(
				"SELECT released_at IS NOT NULL FROM field_slot_occupancies WHERE id = ?",
				Boolean.class, occupancyId);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private final class BookingReserveWork implements ReserveOccupancyWork<Boolean> {
		private final long bookingId;
		private final OccupancyClaim claim;
		private BookingState state;

		private BookingReserveWork(long bookingId, OccupancyClaim claim) {
			this.bookingId = bookingId;
			this.claim = claim;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(claim.key());
		}

		@Override
		public void lockAndReread() {
			state = jdbcTemplate.queryForObject("""
					SELECT occupancy_id, occupancy_source_id, occupancy_source_type
					FROM bookings WHERE id = ? FOR UPDATE
					""", this::mapBookingState, bookingId);
		}

		private BookingState mapBookingState(ResultSet resultSet, int row) throws SQLException {
			return new BookingState(
					resultSet.getObject("occupancy_id", UUID.class),
					resultSet.getObject("occupancy_source_id", UUID.class),
					resultSet.getString("occupancy_source_type"));
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.booking(bookingId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(state.occupancyId());
		}

		@Override
		public OccupancyClaim authoritativeClaim() {
			return claim;
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			jdbcTemplate.update("""
					UPDATE bookings SET status = 'CONFIRMED', occupancy_id = ?,
					    occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyReference.getOccupancyId(), occupancyReference.getSourceId(),
					occupancyReference.getSourceType().name(), bookingId);
		}

		@Override
		public Boolean result() {
			return Boolean.TRUE;
		}
	}

	private record BookingState(UUID occupancyId, UUID sourceId, String sourceType) {
	}

	private record Fixture(
			long ownerId,
			long customerId,
			long fieldId,
			long planId,
			List<Long> templateIds,
			String ownerToken,
			String foreignToken) {
	}
}
