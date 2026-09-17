package com.footballbooking.occupancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.postgresql.util.PSQLException;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.occupancy.domain.FieldOccupancyDayId;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.FieldOccupancyDayRepository;
import com.footballbooking.occupancy.infrastructure.FieldSlotOccupancyRepository;

@SpringBootTest
class OccupancyPersistenceIntegrationTests extends PostgresIntegrationTest {

	private static final LocalDate BOOKING_DATE = LocalDate.of(2035, 1, 1);
	private static final Instant SLOT_START = Instant.parse("2035-01-01T11:00:00Z");
	private static final Instant SLOT_END = Instant.parse("2035-01-01T12:00:00Z");
	private static final Instant CREATED_AT = Instant.parse("2034-12-01T00:00:00Z");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private FieldOccupancyDayRepository dayRepository;

	@Autowired
	private FieldSlotOccupancyRepository occupancyRepository;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void guardRowIsIdempotentUniqueAndLockable() {
		Fixture fixture = createFixture();
		FieldOccupancyDayId key = new FieldOccupancyDayId(fixture.fieldId(), BOOKING_DATE);

		transactionTemplate.executeWithoutResult(ignored -> {
			assertThat(dayRepository.insertIfAbsent(
					fixture.fieldId(), BOOKING_DATE, CREATED_AT)).isOne();
			assertThat(dayRepository.insertIfAbsent(
					fixture.fieldId(), BOOKING_DATE, CREATED_AT.plusSeconds(1))).isZero();
			assertThat(dayRepository.findByIdForUpdate(key)).isPresent();
		});

		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_occupancy_days
				WHERE field_id = ? AND booking_date = ?
				""", Integer.class, fixture.fieldId(), BOOKING_DATE)).isOne();
		assertThat(dayRepository.findById(key)).get()
				.extracting(day -> day.getCreatedAt())
				.isEqualTo(CREATED_AT);
	}

	@Test
	void bookingOccupancyPersistsCanonicalRangeAndReleaseKeepsImmutableHistory() {
		Fixture fixture = createFixture();
		long bookingId = insertFixedBooking(fixture, "BK-OCC-HISTORY", "CONFIRMED");
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();

		linkFixedBookingOccupancy(
				fixture, bookingId, occupancyId, sourceId,
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false);

		assertThat(occupancyRepository.findById(occupancyId)).get().satisfies(occupancy -> {
			assertThat(occupancy.isActive()).isTrue();
			assertThat(occupancy.getBookingDate()).isEqualTo(BOOKING_DATE);
			assertThat(occupancy.getStartAt()).isEqualTo(SLOT_START);
			assertThat(occupancy.getEndAt()).isEqualTo(SLOT_END);
			assertThat(occupancy.getSourceType()).isEqualTo(OccupancySourceType.ONLINE_BOOKING);
			assertThat(occupancy.getSourceId()).isEqualTo(sourceId);
			assertThat(occupancy.getSlotPlan().getId()).isEqualTo(fixture.planId());
			assertThat(occupancy.getSlotTemplate().getId()).isEqualTo(fixture.templateId());
		});
		assertThat(jdbcTemplate.queryForObject("""
				SELECT lower_inc(occupied_during) AND NOT upper_inc(occupied_during)
				FROM field_slot_occupancies WHERE id = ?
				""", Boolean.class, occupancyId)).isTrue();

		Instant releasedAt = Instant.parse("2034-12-15T00:00:00Z");
		UUID releaseCorrelation = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			jdbcTemplate.update("""
					UPDATE bookings
					SET status = 'CANCELLED', cancelled_at = ?, updated_at = ?
					WHERE id = ?
				""", sqlTimestamp(releasedAt), sqlTimestamp(releasedAt), bookingId);
			jdbcTemplate.update("""
					UPDATE field_slot_occupancies
					SET released_at = ?, released_actor_type = 'SYSTEM',
					    release_reason = 'BOOKING_CANCELLED', release_correlation_id = ?,
					    version = version + 1
					WHERE id = ?
					""", sqlTimestamp(releasedAt), releaseCorrelation, occupancyId);
		});

		assertThat(occupancyRepository.findById(occupancyId)).get().satisfies(occupancy -> {
			assertThat(occupancy.isActive()).isFalse();
			assertThat(occupancy.getReleasedAt()).isEqualTo(releasedAt);
			assertThat(occupancy.getReleaseReason()).isEqualTo("BOOKING_CANCELLED");
			assertThat(occupancy.getReleaseCorrelationId()).isEqualTo(releaseCorrelation);
		});
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM field_slot_occupancies WHERE id = ?",
				Integer.class, occupancyId)).isOne();

		assertConstraintViolation(() -> jdbcTemplate.update("""
				UPDATE field_slot_occupancies SET start_at = start_at + INTERVAL '1 minute'
				WHERE id = ?
				""", occupancyId), "ck_field_slot_occupancies_history_immutable");
		assertConstraintViolation(() -> jdbcTemplate.update(
				"DELETE FROM field_slot_occupancies WHERE id = ?", occupancyId),
				"ck_field_slot_occupancies_history_immutable");
	}

	@Test
	void deferredValidationRejectsOrphanAndLifecycleDriftAtCommit() {
		Fixture fixture = createFixture();
		UUID orphanOccupancyId = UUID.randomUUID();

		assertConstraintViolation(() -> transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertFixedOccupancy(
					fixture, orphanOccupancyId, UUID.randomUUID(),
					OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false);
		}), "ck_field_slot_occupancies_source_consistency");

		long activeBookingId = insertFixedBooking(fixture, "BK-OCC-ACTIVE-RELEASED", "CONFIRMED");
		assertConstraintViolation(() -> linkFixedBookingOccupancy(
				fixture, activeBookingId, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, true),
				"ck_field_slot_occupancies_lifecycle_consistency");

		long inactiveBookingId = insertFixedBooking(fixture, "BK-OCC-INACTIVE-ACTIVE", "CANCELLED");
		assertConstraintViolation(() -> linkFixedBookingOccupancy(
				fixture, inactiveBookingId, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false),
				"ck_field_slot_occupancies_lifecycle_consistency");
	}

	@Test
	void compositeForeignKeysRejectWrongFieldPlanTemplateAndPartialSourceReference() {
		Fixture fixture = createFixture();
		UUID occupancyId = UUID.randomUUID();

		assertConstraintViolation(() -> transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.otherFieldId(), BOOKING_DATE);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, slot_plan_id, slot_template_id,
					    start_at, end_at, source_type, source_id, created_at,
					    created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, ?, ?, 'ONLINE_BOOKING', ?, ?, 'SYSTEM', ?)
					""",
					occupancyId, fixture.otherFieldId(), BOOKING_DATE,
					fixture.planId(), fixture.templateId(),
					sqlTimestamp(SLOT_START), sqlTimestamp(SLOT_END),
					UUID.randomUUID(), sqlTimestamp(CREATED_AT), UUID.randomUUID());
		}), "fk_field_slot_occupancies_plan_field");

		long bookingId = insertFixedBooking(fixture, "BK-OCC-PARTIAL-REF", "CONFIRMED");
		assertConstraintViolation(() -> jdbcTemplate.update(
				"UPDATE bookings SET occupancy_id = ? WHERE id = ?",
				UUID.randomUUID(), bookingId), "fk_bookings_occupancy_source");

		Fixture secondSlotFixture = createFixture();
		long duplicateSourceBooking = insertFixedBooking(
				secondSlotFixture, "BK-OCC-SOURCE-2", "CONFIRMED");
		UUID stableSourceId = UUID.randomUUID();
		linkFixedBookingOccupancy(
				fixture, bookingId, UUID.randomUUID(), stableSourceId,
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false);
		assertConstraintViolation(() -> linkFixedBookingOccupancy(
				secondSlotFixture, duplicateSourceBooking, UUID.randomUUID(), stableSourceId,
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false),
				"uk_bookings_occupancy_source_identity");

		Fixture wrongTemplateFixture = createFixture();
		assertConstraintViolation(() -> transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(wrongTemplateFixture.fieldId(), BOOKING_DATE);
			jdbcTemplate.update("""
					INSERT INTO field_slot_occupancies (
					    id, field_id, booking_date, slot_plan_id, slot_template_id,
					    start_at, end_at, source_type, source_id, created_at,
					    created_actor_type, correlation_id)
					VALUES (?, ?, ?, ?, ?, ?, ?, 'ONLINE_BOOKING', ?, ?, 'SYSTEM', ?)
					""",
					UUID.randomUUID(), wrongTemplateFixture.fieldId(), BOOKING_DATE,
					wrongTemplateFixture.planId(), wrongTemplateFixture.otherTemplateId(),
					sqlTimestamp(SLOT_START), sqlTimestamp(SLOT_END),
					UUID.randomUUID(), sqlTimestamp(CREATED_AT), UUID.randomUUID());
		}), "fk_field_slot_occupancies_template_plan");
	}

	@Test
	void schemaRepresentsEveryApprovedSourceAndLegacyQuarantineMapping() {
		Fixture onlineFixture = createFixture();
		Fixture offlineFixture = createFixture();
		Fixture legacyFixture = createFixture();
		Fixture blockFixture = createFixture();
		Fixture closureFixture = createFixture();
		Fixture quarantineFixture = createFixture();

		linkFixedBookingOccupancy(
				onlineFixture,
				insertFixedBooking(onlineFixture, "BK-OCC-ONLINE", "CONFIRMED"),
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.ONLINE_BOOKING,
				SLOT_START, SLOT_END, false);
		linkFixedBookingOccupancy(
				offlineFixture,
				insertFixedBooking(offlineFixture, "BK-OCC-OFFLINE", "CONFIRMED"),
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.OFFLINE_BOOKING,
				SLOT_START, SLOT_END, false);
		linkRangeBookingOccupancy(
				legacyFixture,
				insertLegacyBooking(legacyFixture, "BK-OCC-LEGACY", "PENDING_CONFIRMATION"),
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.LEGACY_BOOKING,
				SLOT_START, SLOT_END, false);

		long blockId = insertOverride(
				blockFixture, "BLOCKED", "SLOT", blockFixture.templateId());
		linkFixedOverrideOccupancy(
				blockFixture, blockId, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.OWNER_BLOCK, SLOT_START, SLOT_END);

		long closureId = insertOverride(closureFixture, "CLOSED", "FULL_DAY", null);
		Instant dayStart = Instant.parse("2034-12-31T17:00:00Z");
		Instant dayEnd = Instant.parse("2035-01-01T17:00:00Z");
		linkRangeOverrideOccupancy(
				closureFixture, closureId, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.CLOSURE, dayStart, dayEnd);

		long quarantinedBookingId = insertLegacyBooking(
				quarantineFixture, "BK-OCC-QUARANTINE", "PENDING_CONFIRMATION");
		UUID caseId = UUID.randomUUID();
		UUID quarantineOccupancyId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(quarantineFixture.fieldId(), BOOKING_DATE);
			insertRangeOccupancy(
					quarantineFixture.fieldId(), quarantineOccupancyId, caseId,
					OccupancySourceType.LEGACY_QUARANTINE, dayStart, dayEnd);
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_cases (
					    id, occupancy_id, field_id, booking_date, case_kind,
					    review_reference, created_at)
					VALUES (?, ?, ?, ?, 'UNKNOWN_RANGE', ?, ?)
					""", caseId, quarantineOccupancyId, quarantineFixture.fieldId(), BOOKING_DATE,
					"CASE-" + caseId, sqlTimestamp(CREATED_AT));
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
					VALUES (?, ?, ?)
					""", caseId, quarantinedBookingId, sqlTimestamp(CREATED_AT));
		});

		assertThat(jdbcTemplate.queryForList("""
				SELECT DISTINCT source_type FROM field_slot_occupancies ORDER BY source_type
				""", String.class)).containsExactly(
				"CLOSURE", "LEGACY_BOOKING", "LEGACY_QUARANTINE",
				"OFFLINE_BOOKING", "ONLINE_BOOKING", "OWNER_BLOCK");
		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM legacy_occupancy_case_bookings WHERE case_id = ?
				""", Integer.class, caseId)).isOne();
	}

	@Test
	void activeConstraintsRejectSameKeyAndRangeOverlapButAllowAdjacency() {
		Fixture fixture = createFixture();
		Fixture secondSlotFixture = withAdditionalSlot(fixture, "Overlapping Occupancy Plan");
		long first = insertFixedBooking(fixture, "BK-OCC-OVERLAP-1", "CONFIRMED");
		long overlappingTemplate = insertFixedBooking(
				secondSlotFixture, "BK-OCC-OVERLAP-2", "CONFIRMED");
		long releasedDuplicateKey = insertFixedBooking(
				fixture, "BK-OCC-RELEASED-DUPLICATE", "CANCELLED");
		Instant adjacentStart = SLOT_END;
		Instant adjacentEnd = Instant.parse("2035-01-01T13:00:00Z");
		long adjacent = insertLegacyBookingRange(
				fixture, "BK-OCC-ADJACENT", "CONFIRMED",
				LocalTime.of(19, 0), LocalTime.of(20, 0), adjacentStart, adjacentEnd);

		linkFixedBookingOccupancy(
				fixture, first, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false);
		assertConstraintViolation(() -> transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertFixedOccupancy(
					fixture, UUID.randomUUID(), UUID.randomUUID(),
					OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false);
		}),
				"ux_field_slot_occupancies_active_slot");
		assertConstraintViolation(() -> linkFixedBookingOccupancy(
				secondSlotFixture, overlappingTemplate, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false),
				"ex_field_slot_occupancies_active_range");
		linkFixedBookingOccupancy(
				fixture, releasedDuplicateKey, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, true);
		linkRangeBookingOccupancy(
				fixture, adjacent, UUID.randomUUID(), UUID.randomUUID(),
				OccupancySourceType.LEGACY_BOOKING, adjacentStart, adjacentEnd, false);

		assertThat(occupancyRepository.findByFieldIdAndBookingDateOrderByStartAt(
				fixture.fieldId(), BOOKING_DATE)).hasSize(3);
		assertThat(indexExists("ux_field_slot_occupancies_active_slot")).isTrue();
		assertThat(constraintExists("ex_field_slot_occupancies_active_range")).isTrue();
	}

	@Test
	void concurrentOnlineBookingAndOwnerBlockAllowExactlyOneActiveClaim() throws Exception {
		Fixture fixture = createFixture();
		long bookingId = insertFixedBooking(fixture, "BK-OCC-CONCURRENT", "CONFIRMED");
		long overrideId = insertOverride(
				fixture, "BLOCKED", "SLOT", fixture.templateId());
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> bookingResult = executor.submit(() -> attemptConcurrentClaim(
					ready,
					start,
					() -> linkFixedBookingOccupancy(
							fixture, bookingId, UUID.randomUUID(), UUID.randomUUID(),
							OccupancySourceType.ONLINE_BOOKING, SLOT_START, SLOT_END, false)));
			Future<Boolean> blockResult = executor.submit(() -> attemptConcurrentClaim(
					ready,
					start,
					() -> linkFixedOverrideOccupancy(
							fixture, overrideId, UUID.randomUUID(), UUID.randomUUID(),
							OccupancySourceType.OWNER_BLOCK, SLOT_START, SLOT_END)));

			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(bookingResult.get(20, TimeUnit.SECONDS))
					.isNotEqualTo(blockResult.get(20, TimeUnit.SECONDS));
		}

		assertThat(jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_slot_occupancies
				WHERE field_id = ? AND booking_date = ? AND released_at IS NULL
				""", Integer.class, fixture.fieldId(), BOOKING_DATE)).isOne();
	}

	private Fixture createFixture() {
		String fixtureToken = UUID.randomUUID().toString();
		long ownerId = jdbcTemplate.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, role, status)
				VALUES (?, 'hash', 'Occupancy Owner', 'OWNER', 'ACTIVE')
				RETURNING id
				""", Long.class, "occupancy-owner-" + fixtureToken + "@example.com");
		long customerId = jdbcTemplate.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, role, status)
				VALUES (?, 'hash', 'Occupancy Customer', 'CUSTOMER', 'ACTIVE')
				RETURNING id
				""", Long.class, "occupancy-customer-" + fixtureToken + "@example.com");
		long stadiumId = jdbcTemplate.queryForObject("""
				INSERT INTO stadiums (owner_id, name, address, city, phone, status)
				VALUES (?, 'Occupancy Stadium', '1 Ledger Street', 'Ho Chi Minh City',
				        '+84901234567', 'ACTIVE')
				RETURNING id
				""", Long.class, ownerId);
		long fieldId = insertField(stadiumId, "Occupancy Field");
		long otherFieldId = insertField(stadiumId, "Other Occupancy Field");
		long planId = insertPlan(fieldId, "Occupancy Plan");
		long otherPlanId = insertPlan(otherFieldId, "Other Occupancy Plan");
		long templateId = insertTemplate(planId);
		long otherTemplateId = insertTemplate(otherPlanId);
		return new Fixture(
				customerId, fieldId, otherFieldId, planId, templateId, otherTemplateId);
	}

	private Fixture withAdditionalSlot(Fixture fixture, String planName) {
		long planId = insertPlan(fixture.fieldId(), planName);
		long templateId = insertTemplate(planId);
		return new Fixture(
				fixture.customerId(), fixture.fieldId(), fixture.otherFieldId(),
				planId, templateId, fixture.otherTemplateId());
	}

	private long insertField(long stadiumId, String name) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO fields (stadium_id, name, field_type, status)
				VALUES (?, ?, 'FIVE_A_SIDE', 'ACTIVE') RETURNING id
				""", Long.class, stadiumId, name);
	}

	private long insertPlan(long fieldId, String name) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_plans (
				    field_id, name, duration_minutes, break_minutes,
				    window_start_time, window_end_time, effective_from, status)
				VALUES (?, ?, 60, 0, TIME '18:00', TIME '20:00', DATE '2030-01-01', 'PUBLISHED')
				RETURNING id
				""", Long.class, fieldId, name);
	}

	private long insertTemplate(long planId) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_templates (
				    slot_plan_id, start_time, end_time, price_amount,
				    is_bookable, display_order)
				VALUES (?, TIME '18:00', TIME '19:00', 100000, TRUE, 0)
				RETURNING id
				""", Long.class, planId);
	}

	private long insertFixedBooking(Fixture fixture, String code, String status) {
		Instant lifecycleAt = status.equals("CANCELLED") ? CREATED_AT.plusSeconds(3600) : null;
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date,
				    start_time, end_time, unit_price, total_price, status,
				    contact_name, contact_phone, pricing_mode, slot_template_id,
				    slot_duration_minutes, fixed_slot_price,
				    booking_price_amount, gross_amount, snapshot_currency,
				    financial_snapshot_provenance,
				    cancellation_policy_snapshot_provenance,
				    start_at, end_at, cancelled_at, temporal_snapshot_provenance,
				    created_at, updated_at)
				VALUES (?, ?, ?, ?, TIME '18:00', TIME '19:00', 100000, 100000, ?,
				        'Occupancy Customer', '+84901234567', 'FIXED_SLOT', ?, 60, 100000,
				        100000, 100000, 'VND', 'NATIVE', 'LEGACY_UNKNOWN',
				        ?, ?, ?, 'NATIVE', ?, ?)
				RETURNING id
				""", Long.class,
				code, fixture.customerId(), fixture.fieldId(), BOOKING_DATE, status,
				fixture.templateId(), sqlTimestamp(SLOT_START), sqlTimestamp(SLOT_END),
				sqlTimestamp(lifecycleAt), sqlTimestamp(CREATED_AT), sqlTimestamp(CREATED_AT));
	}

	private long insertLegacyBooking(Fixture fixture, String code, String status) {
		return insertLegacyBookingRange(
				fixture, code, status, LocalTime.of(18, 0), LocalTime.of(19, 0),
				SLOT_START, SLOT_END);
	}

	private long insertLegacyBookingRange(
			Fixture fixture,
			String code,
			String status,
			LocalTime startTime,
			LocalTime endTime,
			Instant startAt,
			Instant endAt) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date,
				    start_time, end_time, unit_price, total_price, status,
				    contact_name, contact_phone, pricing_mode,
				    booking_price_amount, gross_amount, snapshot_currency,
				    financial_snapshot_provenance,
				    cancellation_policy_snapshot_provenance,
				    start_at, end_at, temporal_snapshot_provenance,
				    temporal_snapshot_derivation_rule,
				    temporal_snapshot_derivation_version,
				    created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, 100000, 100000, ?,
				        'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
				        100000, 100000, 'VND', 'LEGACY_EXACT', 'LEGACY_UNKNOWN',
				        ?, ?, 'LEGACY_DERIVED_EXACT',
				        'BOOKING_LOCAL_DATE_TIME_ASIA_HO_CHI_MINH_V1', 1, ?, ?)
				RETURNING id
				""", Long.class,
				code, fixture.customerId(), fixture.fieldId(), BOOKING_DATE,
				startTime, endTime, status,
				sqlTimestamp(startAt), sqlTimestamp(endAt),
				sqlTimestamp(CREATED_AT), sqlTimestamp(CREATED_AT));
	}

	private long insertOverride(
			Fixture fixture,
			String status,
			String scope,
			Long templateId) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_overrides (
				    field_id, specific_date, override_scope, slot_template_id,
				    availability_status, reason)
				VALUES (?, ?, ?, ?, ?, 'Occupancy integration fixture')
				RETURNING id
				""", Long.class,
				fixture.fieldId(), BOOKING_DATE, scope, templateId, status);
	}

	private void linkFixedBookingOccupancy(
			Fixture fixture,
			long bookingId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt,
			boolean released) {
		transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertFixedOccupancy(
					fixture, occupancyId, sourceId, sourceType, startAt, endAt, released);
			insertBookingGeneration(bookingId, occupancyId, sourceId, sourceType);
			jdbcTemplate.update("""
					UPDATE bookings
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), bookingId);
		});
	}

	private void linkRangeBookingOccupancy(
			Fixture fixture,
			long bookingId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt,
			boolean released) {
		transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertRangeOccupancy(
					fixture.fieldId(), occupancyId, sourceId, sourceType, startAt, endAt);
			if (released) {
				jdbcTemplate.update("""
						UPDATE field_slot_occupancies
						SET released_at = ?, released_actor_type = 'MIGRATION',
						    release_reason = 'TEST_RELEASE', release_correlation_id = ?
						WHERE id = ?
						""", sqlTimestamp(CREATED_AT.plusSeconds(60)), UUID.randomUUID(), occupancyId);
			}
			insertBookingGeneration(bookingId, occupancyId, sourceId, sourceType);
			jdbcTemplate.update("""
					UPDATE bookings
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), bookingId);
		});
	}

	private void insertDay(long fieldId, LocalDate date) {
		jdbcTemplate.update("""
				INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
				VALUES (?, ?, ?) ON CONFLICT DO NOTHING
				""", fieldId, date, sqlTimestamp(CREATED_AT));
	}

	private void insertFixedOccupancy(
			Fixture fixture,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt,
			boolean released) {
		jdbcTemplate.update("""
				INSERT INTO field_slot_occupancies (
				    id, field_id, booking_date, slot_plan_id, slot_template_id,
				    start_at, end_at, source_type, source_id, created_at,
				    created_actor_type, correlation_id,
				    released_at, released_actor_type, release_reason, release_correlation_id)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYSTEM', ?,
				        ?, ?, ?, ?)
				""",
				occupancyId, fixture.fieldId(), BOOKING_DATE,
				fixture.planId(), fixture.templateId(), sqlTimestamp(startAt), sqlTimestamp(endAt),
				sourceType.name(), sourceId, sqlTimestamp(CREATED_AT), UUID.randomUUID(),
				released ? sqlTimestamp(CREATED_AT.plusSeconds(60)) : null,
				released ? "SYSTEM" : null,
				released ? "TEST_RELEASE" : null,
				released ? UUID.randomUUID() : null);
	}

	private void linkFixedOverrideOccupancy(
			Fixture fixture,
			long overrideId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt) {
		transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertFixedOccupancy(
					fixture, occupancyId, sourceId, sourceType, startAt, endAt, false);
			insertOverrideGeneration(overrideId, occupancyId, sourceId, sourceType);
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), overrideId);
		});
	}

	private void linkRangeOverrideOccupancy(
			Fixture fixture,
			long overrideId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt) {
		transactionTemplate.executeWithoutResult(ignored -> {
			insertDay(fixture.fieldId(), BOOKING_DATE);
			insertRangeOccupancy(
					fixture.fieldId(), occupancyId, sourceId, sourceType, startAt, endAt);
			insertOverrideGeneration(overrideId, occupancyId, sourceId, sourceType);
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", occupancyId, sourceId, sourceType.name(), overrideId);
		});
	}

	private void insertBookingGeneration(
			long bookingId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		jdbcTemplate.update("""
				INSERT INTO occupancy_source_generations (
				    occupancy_id, source_id, source_type, generation_number,
				    booking_id, created_at)
				VALUES (?, ?, ?, 1, ?, ?)
				""", occupancyId, sourceId, sourceType.name(), bookingId,
				sqlTimestamp(CREATED_AT));
	}

	private void insertOverrideGeneration(
			long overrideId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		jdbcTemplate.update("""
				INSERT INTO occupancy_source_generations (
				    occupancy_id, source_id, source_type, generation_number,
				    field_slot_override_id, created_at)
				VALUES (?, ?, ?, 1, ?, ?)
				""", occupancyId, sourceId, sourceType.name(), overrideId,
				sqlTimestamp(CREATED_AT));
	}

	private void insertRangeOccupancy(
			long fieldId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			Instant startAt,
			Instant endAt) {
		jdbcTemplate.update("""
				INSERT INTO field_slot_occupancies (
				    id, field_id, booking_date, start_at, end_at,
				    source_type, source_id, created_at, created_actor_type, correlation_id)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'MIGRATION', ?)
				""", occupancyId, fieldId, BOOKING_DATE,
				sqlTimestamp(startAt), sqlTimestamp(endAt),
				sourceType.name(), sourceId, sqlTimestamp(CREATED_AT), UUID.randomUUID());
	}

	private Timestamp sqlTimestamp(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

	private boolean indexExists(String indexName) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
				SELECT EXISTS (
				  SELECT 1 FROM pg_indexes
				  WHERE schemaname = 'public' AND indexname = ?
				)
				""", Boolean.class, indexName));
	}

	private boolean constraintExists(String constraintName) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
				SELECT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = ?)
				""", Boolean.class, constraintName));
	}

	private boolean attemptConcurrentClaim(
			CountDownLatch ready,
			CountDownLatch start,
			ThrowingCallable action) throws Exception {
		ready.countDown();
		if (!start.await(10, TimeUnit.SECONDS)) {
			throw new IllegalStateException("Timed out waiting to start occupancy race");
		}
		try {
			action.call();
			return true;
		} catch (Throwable exception) {
			String constraint = postgresConstraint(exception);
			if ("ux_field_slot_occupancies_active_slot".equals(constraint)
					|| "ex_field_slot_occupancies_active_range".equals(constraint)) {
				return false;
			}
			if (exception instanceof Exception checkedException) {
				throw checkedException;
			}
			throw new AssertionError("Unexpected occupancy race failure", exception);
		}
	}

	private void assertConstraintViolation(
			ThrowingCallable action,
			String expectedConstraint) {
		Throwable thrown = catchThrowable(action);
		assertThat(thrown).isNotNull();
		assertThat(postgresConstraint(thrown)).isEqualTo(expectedConstraint);
	}

	private String postgresConstraint(Throwable thrown) {
		Throwable current = thrown;
		while (current != null && !(current instanceof PSQLException)) {
			current = current.getCause();
		}
		if (!(current instanceof PSQLException postgres)
				|| postgres.getServerErrorMessage() == null) {
			return null;
		}
		return postgres.getServerErrorMessage().getConstraint();
	}

	private record Fixture(
			long customerId,
			long fieldId,
			long otherFieldId,
			long planId,
			long templateId,
			long otherTemplateId) {
	}
}
