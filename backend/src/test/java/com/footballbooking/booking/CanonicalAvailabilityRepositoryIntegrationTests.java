package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.booking.infrastructure.BookingAvailabilityRepository;
import com.footballbooking.booking.infrastructure.FixedSlotAvailabilityCandidate;
import com.footballbooking.occupancy.domain.OccupancySourceType;

@SpringBootTest
class CanonicalAvailabilityRepositoryIntegrationTests extends PostgresIntegrationTest {

	private static final LocalDate BOOKING_DATE = LocalDate.of(2035, 1, 1);
	private static final Instant CREATED_AT = Instant.parse("2034-12-01T00:00:00Z");

	@Autowired
	private BookingAvailabilityRepository availabilityRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Autowired
	private DataSource dataSource;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void everyCanonicalSourceBlocksAllAndOnlyOverlappingFixedCandidates() {
		for (OccupancySourceType sourceType : OccupancySourceType.values()) {
			Fixture fixture = createFixture();
			switch (sourceType) {
				case ONLINE_BOOKING, OFFLINE_BOOKING -> linkFixedBooking(
						fixture, sourceType, 1, "CONFIRMED", false);
				case OWNER_BLOCK -> linkFixedOverride(fixture, sourceType, 1, false);
				case CLOSURE -> linkFullDayClosure(fixture);
				case LEGACY_BOOKING -> linkLegacyRangeBooking(
						fixture, LocalTime.of(18, 30), LocalTime.of(20, 30), false);
				case LEGACY_QUARANTINE -> linkQuarantineFullDay(fixture);
			}

			Set<Long> available = available(fixture);
			if (sourceType == OccupancySourceType.CLOSURE
					|| sourceType == OccupancySourceType.LEGACY_BOOKING
					|| sourceType == OccupancySourceType.LEGACY_QUARANTINE) {
				assertThat(available).as(sourceType.name()).isEmpty();
			}
			else {
				assertThat(available).as(sourceType.name()).containsExactly(
						fixture.templateIds().get(0), fixture.templateIds().get(2));
			}

			cleanDatabase();
		}
	}

	@Test
	void rangeAntiJoinUsesHalfOpenBoundariesAndCannotBeBypassedByTemplateIdentity() {
		Fixture crossTemplate = createFixture();
		long otherPlanId = insertPlan(crossTemplate.fieldId(), "Versioned overlap plan");
		long otherTemplateId = insertTemplate(
				otherPlanId, LocalTime.of(18, 30), LocalTime.of(19, 30), 0);
		linkFixedBooking(
				crossTemplate,
				OccupancySourceType.ONLINE_BOOKING,
				otherPlanId,
				otherTemplateId,
				LocalTime.of(18, 30),
				LocalTime.of(19, 30),
				"CONFIRMED",
				false);

		assertThat(available(crossTemplate)).containsExactly(
				crossTemplate.templateIds().get(2));

		cleanDatabase();
		Fixture adjacent = createFixture();
		linkLegacyRangeBooking(adjacent, LocalTime.of(21, 0), LocalTime.of(22, 0), false);
		assertThat(available(adjacent)).containsExactlyElementsOf(adjacent.templateIds());
	}

	@Test
	void releasedHistoryDoesNotBlockAvailability() {
		Fixture fixture = createFixture();
		linkFixedBooking(
				fixture, OccupancySourceType.ONLINE_BOOKING, 1, "CANCELLED", true);

		assertThat(available(fixture)).containsExactlyElementsOf(fixture.templateIds());
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM field_slot_occupancies WHERE released_at IS NOT NULL",
				Integer.class)).isOne();
	}

	@Test
	void releaseIsInvisibleUntilCommitAndRollbackKeepsTheSlotClosed() throws Exception {
		Fixture committed = createFixture();
		LinkedBooking first = linkFixedBooking(
				committed, OccupancySourceType.ONLINE_BOOKING, 1, "CONFIRMED", false);
		try (Connection writer = dataSource.getConnection()) {
			writer.setAutoCommit(false);
			releaseBooking(writer, first);
			assertThat(available(committed)).doesNotContain(committed.templateIds().get(1));
			writer.commit();
		}
		assertThat(available(committed)).containsExactlyElementsOf(committed.templateIds());

		cleanDatabase();
		Fixture rolledBack = createFixture();
		LinkedBooking second = linkFixedBooking(
				rolledBack, OccupancySourceType.ONLINE_BOOKING, 1, "CONFIRMED", false);
		try (Connection writer = dataSource.getConnection()) {
			writer.setAutoCommit(false);
			releaseBooking(writer, second);
			assertThat(available(rolledBack)).doesNotContain(rolledBack.templateIds().get(1));
			writer.rollback();
		}
		assertThat(available(rolledBack)).containsExactly(
				rolledBack.templateIds().get(0), rolledBack.templateIds().get(2));
	}

	@Test
	void replaceBecomesVisibleAtomicallyAfterCommitAndRollsBackAsOneUnit() throws Exception {
		Fixture committed = createFixture();
		LinkedOverride first = linkFixedOverride(
				committed, OccupancySourceType.OWNER_BLOCK, 1, false);
		try (Connection writer = dataSource.getConnection()) {
			writer.setAutoCommit(false);
			replaceOverride(writer, committed, first, 2);
			assertThat(available(committed)).containsExactly(
					committed.templateIds().get(0), committed.templateIds().get(2));
			writer.commit();
		}
		assertThat(available(committed)).containsExactly(
				committed.templateIds().get(0), committed.templateIds().get(1));

		cleanDatabase();
		Fixture rolledBack = createFixture();
		LinkedOverride second = linkFixedOverride(
				rolledBack, OccupancySourceType.OWNER_BLOCK, 1, false);
		try (Connection writer = dataSource.getConnection()) {
			writer.setAutoCommit(false);
			replaceOverride(writer, rolledBack, second, 2);
			writer.rollback();
		}
		assertThat(available(rolledBack)).containsExactly(
				rolledBack.templateIds().get(0), rolledBack.templateIds().get(2));
	}

	@Test
	void principalQueryPlanCanUseExactAndActiveRangeIndexes() {
		Fixture fixture = createFixture();
		linkFixedBooking(fixture, OccupancySourceType.ONLINE_BOOKING, 1, "CONFIRMED", false);
		FixedSlotAvailabilityCandidate candidate = fixture.candidates().get(1);

		String exactPlan = explainWithSequentialScanDisabled("""
				SELECT 1 FROM field_slot_occupancies occupancy
				WHERE occupancy.field_id = %d
				  AND occupancy.booking_date = DATE '%s'
				  AND occupancy.slot_template_id = %d
				  AND occupancy.released_at IS NULL
				""".formatted(fixture.fieldId(), BOOKING_DATE, candidate.slotTemplateId()));
		String rangePlan = explainWithSequentialScanDisabled("""
				SELECT 1 FROM field_slot_occupancies occupancy
				WHERE occupancy.field_id = %d
				  AND occupancy.released_at IS NULL
				  AND occupancy.occupied_during && tstzrange(
				      TIMESTAMPTZ '%s', TIMESTAMPTZ '%s', '[)')
				""".formatted(fixture.fieldId(), candidate.startAt(), candidate.endAt()));
		String principalPlan = explainWithSequentialScanDisabled("""
				WITH candidate_slots(slot_template_id, start_at, end_at) AS (
				    VALUES (%d, TIMESTAMPTZ '%s', TIMESTAMPTZ '%s')
				)
				SELECT candidate.slot_template_id
				FROM candidate_slots candidate
				WHERE CASE
				    WHEN EXISTS (
				        SELECT 1 FROM field_slot_occupancies occupancy
				        WHERE occupancy.field_id = %d
				          AND occupancy.booking_date = DATE '%s'
				          AND occupancy.slot_template_id = candidate.slot_template_id
				          AND occupancy.released_at IS NULL
				    ) THEN FALSE
				    ELSE NOT EXISTS (
				        SELECT 1 FROM field_slot_occupancies occupancy
				        WHERE occupancy.field_id = %d
				          AND occupancy.released_at IS NULL
				          AND occupancy.occupied_during
				              && tstzrange(candidate.start_at, candidate.end_at, '[)')
				    )
				END
				""".formatted(
				candidate.slotTemplateId(), candidate.startAt(), candidate.endAt(),
				fixture.fieldId(), BOOKING_DATE, fixture.fieldId()));

		assertThat(exactPlan).containsAnyOf(
				"ux_field_slot_occupancies_active_slot",
				"ex_field_slot_occupancies_active_range");
		assertThat(rangePlan).contains("ex_field_slot_occupancies_active_range");
		assertThat(principalPlan).containsAnyOf(
				"ux_field_slot_occupancies_active_slot",
				"ex_field_slot_occupancies_active_range");
	}

	private Fixture createFixture() {
		String token = UUID.randomUUID().toString();
		long ownerId = insertUser("owner-" + token + "@example.com", "OWNER");
		long customerId = insertUser("customer-" + token + "@example.com", "CUSTOMER");
		long stadiumId = jdbcTemplate.queryForObject("""
				INSERT INTO stadiums (owner_id, name, address, city, phone, status)
				VALUES (?, 'Availability Stadium', '1 Query Street', 'Ho Chi Minh City',
				        '+84901234567', 'ACTIVE') RETURNING id
				""", Long.class, ownerId);
		long fieldId = jdbcTemplate.queryForObject("""
				INSERT INTO fields (stadium_id, name, field_type, status)
				VALUES (?, 'Availability Field', 'FIVE_A_SIDE', 'ACTIVE') RETURNING id
				""", Long.class, stadiumId);
		long planId = insertPlan(fieldId, "Canonical fixed plan");
		List<Long> templates = List.of(
				insertTemplate(planId, LocalTime.of(18, 0), LocalTime.of(19, 0), 0),
				insertTemplate(planId, LocalTime.of(19, 0), LocalTime.of(20, 0), 1),
				insertTemplate(planId, LocalTime.of(20, 0), LocalTime.of(21, 0), 2));
		List<FixedSlotAvailabilityCandidate> candidates = List.of(
				candidate(templates.get(0), LocalTime.of(18, 0), LocalTime.of(19, 0)),
				candidate(templates.get(1), LocalTime.of(19, 0), LocalTime.of(20, 0)),
				candidate(templates.get(2), LocalTime.of(20, 0), LocalTime.of(21, 0)));
		return new Fixture(customerId, fieldId, planId, templates, candidates);
	}

	private long insertUser(String email, String role) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, role, status)
				VALUES (?, 'hash', 'Availability User', ?, 'ACTIVE') RETURNING id
				""", Long.class, email, role);
	}

	private long insertPlan(long fieldId, String name) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_plans (
				    field_id, name, duration_minutes, break_minutes, window_start_time,
				    window_end_time, effective_from, effective_to, status)
				VALUES (?, ?, 60, 0, TIME '18:00', TIME '22:00', DATE '2030-01-01',
				        DATE '2040-01-01', 'PUBLISHED') RETURNING id
				""", Long.class, fieldId, name);
	}

	private long insertTemplate(
			long planId,
			LocalTime start,
			LocalTime end,
			int order) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_templates (
				    slot_plan_id, start_time, end_time, price_amount, is_bookable, display_order)
				VALUES (?, ?, ?, 100000, TRUE, ?) RETURNING id
				""", Long.class, planId, start, end, order);
	}

	private FixedSlotAvailabilityCandidate candidate(
			long templateId,
			LocalTime start,
			LocalTime end) {
		BookingTemporalSnapshot.ResolvedInterval interval =
				BookingTemporalSnapshot.resolveFixedSlotInterval(BOOKING_DATE, start, end);
		return new FixedSlotAvailabilityCandidate(
				templateId, interval.startAt(), interval.endAt());
	}

	private Set<Long> available(Fixture fixture) {
		return availabilityRepository.findAvailableCanonicalSlotTemplateIds(
				fixture.fieldId(), BOOKING_DATE, fixture.candidates());
	}

	private LinkedBooking linkFixedBooking(
			Fixture fixture,
			OccupancySourceType sourceType,
			int templateIndex,
			String status,
			boolean released) {
		FixedSlotAvailabilityCandidate candidate = fixture.candidates().get(templateIndex);
		return linkFixedBooking(
				fixture, sourceType, fixture.planId(), candidate.slotTemplateId(),
				local(candidate.startAt()), local(candidate.endAt()), status, released);
	}

	private LinkedBooking linkFixedBooking(
			Fixture fixture,
			OccupancySourceType sourceType,
			long planId,
			long templateId,
			LocalTime start,
			LocalTime end,
			String status,
			boolean released) {
		BookingTemporalSnapshot.ResolvedInterval interval =
				BookingTemporalSnapshot.resolveFixedSlotInterval(BOOKING_DATE, start, end);
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		long[] bookingId = new long[1];
		transactionTemplate.executeWithoutResult(ignored -> {
			bookingId[0] = insertBooking(
					fixture, planId, templateId, start, end,
					interval.startAt(), interval.endAt(), status);
			insertDay(fixture.fieldId());
			insertOccupancy(
					fixture.fieldId(), planId, templateId, interval.startAt(), interval.endAt(),
					sourceType, occupancyId, sourceId, released);
			insertBookingGeneration(bookingId[0], occupancyId, sourceId, sourceType, 1);
			linkBooking(bookingId[0], occupancyId, sourceId, sourceType);
		});
		return new LinkedBooking(bookingId[0], occupancyId);
	}

	private void linkLegacyRangeBooking(
			Fixture fixture,
			LocalTime start,
			LocalTime end,
			boolean released) {
		BookingTemporalSnapshot.ResolvedInterval interval =
				BookingTemporalSnapshot.resolveFixedSlotInterval(BOOKING_DATE, start, end);
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			long bookingId = insertBooking(
					fixture, null, null, start, end,
					interval.startAt(), interval.endAt(),
					released ? "CANCELLED" : "PENDING_CONFIRMATION");
			insertDay(fixture.fieldId());
			insertOccupancy(
					fixture.fieldId(), null, null, interval.startAt(), interval.endAt(),
					OccupancySourceType.LEGACY_BOOKING, occupancyId, sourceId, released);
			insertBookingGeneration(
					bookingId, occupancyId, sourceId, OccupancySourceType.LEGACY_BOOKING, 1);
			linkBooking(bookingId, occupancyId, sourceId, OccupancySourceType.LEGACY_BOOKING);
		});
	}

	private LinkedOverride linkFixedOverride(
			Fixture fixture,
			OccupancySourceType sourceType,
			int templateIndex,
			boolean released) {
		FixedSlotAvailabilityCandidate candidate = fixture.candidates().get(templateIndex);
		String status = sourceType == OccupancySourceType.CLOSURE ? "CLOSED" : "BLOCKED";
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		long[] overrideId = new long[1];
		transactionTemplate.executeWithoutResult(ignored -> {
			overrideId[0] = jdbcTemplate.queryForObject("""
					INSERT INTO field_slot_overrides (
					    field_id, specific_date, override_scope, slot_template_id,
					    availability_status, reason)
					VALUES (?, ?, 'SLOT', ?, ?, 'Availability fixture') RETURNING id
					""", Long.class, fixture.fieldId(), BOOKING_DATE,
					candidate.slotTemplateId(), status);
			insertDay(fixture.fieldId());
			insertOccupancy(
					fixture.fieldId(), fixture.planId(), candidate.slotTemplateId(),
					candidate.startAt(), candidate.endAt(), sourceType,
					occupancyId, sourceId, released);
			insertOverrideGeneration(overrideId[0], occupancyId, sourceId, sourceType, 1);
			linkOverride(overrideId[0], occupancyId, sourceId, sourceType);
		});
		return new LinkedOverride(overrideId[0], occupancyId, sourceId);
	}

	private void linkFullDayClosure(Fixture fixture) {
		Instant dayStart = BOOKING_DATE
				.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		Instant dayEnd = BOOKING_DATE.plusDays(1)
				.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		UUID occupancyId = UUID.randomUUID();
		UUID sourceId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			long overrideId = jdbcTemplate.queryForObject("""
					INSERT INTO field_slot_overrides (
					    field_id, specific_date, override_scope, availability_status, reason)
					VALUES (?, ?, 'FULL_DAY', 'CLOSED', 'Full-day closure fixture')
					RETURNING id
					""", Long.class, fixture.fieldId(), BOOKING_DATE);
			insertDay(fixture.fieldId());
			insertOccupancy(
					fixture.fieldId(), null, null, dayStart, dayEnd,
					OccupancySourceType.CLOSURE, occupancyId, sourceId, false);
			insertOverrideGeneration(
					overrideId, occupancyId, sourceId, OccupancySourceType.CLOSURE, 1);
			linkOverride(overrideId, occupancyId, sourceId, OccupancySourceType.CLOSURE);
		});
	}

	private void linkQuarantineFullDay(Fixture fixture) {
		BookingTemporalSnapshot.ResolvedInterval day =
				BookingTemporalSnapshot.resolveFixedSlotInterval(
						BOOKING_DATE, LocalTime.MIN, LocalTime.MAX);
		Instant dayEnd = BOOKING_DATE.plusDays(1)
				.atStartOfDay(BookingTemporalSnapshot.BUSINESS_ZONE).toInstant();
		UUID caseId = UUID.randomUUID();
		UUID occupancyId = UUID.randomUUID();
		transactionTemplate.executeWithoutResult(ignored -> {
			long bookingId = insertBooking(
					fixture, null, null, LocalTime.of(18, 0), LocalTime.of(19, 0),
					fixture.candidates().get(0).startAt(), fixture.candidates().get(0).endAt(),
					"PENDING_CONFIRMATION");
			insertDay(fixture.fieldId());
			insertOccupancy(
					fixture.fieldId(), null, null, day.startAt(), dayEnd,
					OccupancySourceType.LEGACY_QUARANTINE, occupancyId, caseId, false);
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_cases (
					    id, occupancy_id, field_id, booking_date, case_kind,
					    review_reference, created_at)
					VALUES (?, ?, ?, ?, 'UNKNOWN_RANGE', ?, ?)
					""", caseId, occupancyId, fixture.fieldId(), BOOKING_DATE,
					"CASE-" + caseId, Timestamp.from(CREATED_AT));
			jdbcTemplate.update("""
					INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
					VALUES (?, ?, ?)
					""", caseId, bookingId, Timestamp.from(CREATED_AT));
		});
	}

	private long insertBooking(
			Fixture fixture,
			Long planId,
			Long templateId,
			LocalTime start,
			LocalTime end,
			Instant startAt,
			Instant endAt,
			String status) {
		boolean fixed = templateId != null;
		Instant cancelledAt = "CANCELLED".equals(status) ? CREATED_AT.plusSeconds(60) : null;
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date, start_time, end_time,
				    unit_price, total_price, status, contact_name, contact_phone,
				    pricing_mode, slot_template_id,
				    slot_duration_minutes, fixed_slot_price,
				    booking_price_amount, gross_amount, snapshot_currency,
				    financial_snapshot_provenance,
				    cancellation_policy_snapshot_provenance,
				    start_at, end_at, cancelled_at, temporal_snapshot_provenance,
				    temporal_snapshot_derivation_rule, temporal_snapshot_derivation_version,
				    created_at, updated_at)
				VALUES (?, ?, ?, ?, ?, ?, 100000, 100000, ?, 'Availability Customer',
				        '+84901234567', ?, ?, ?, ?, 100000, 100000, 'VND',
				        'NATIVE', 'LEGACY_UNKNOWN', ?, ?, ?, ?, ?, ?, ?, ?)
				RETURNING id
				""", Long.class,
				"BK-" + UUID.randomUUID().toString().substring(0, 20),
				fixture.customerId(), fixture.fieldId(), BOOKING_DATE,
				start, end, status, fixed ? "FIXED_SLOT" : "HOURLY_LEGACY",
				templateId, fixed ? 60 : null, fixed ? 100000 : null,
				Timestamp.from(startAt), Timestamp.from(endAt), timestamp(cancelledAt),
				fixed ? "NATIVE" : "LEGACY_DERIVED_EXACT",
				fixed ? null : BookingTemporalSnapshot.LEGACY_DERIVATION_RULE,
				fixed ? null : BookingTemporalSnapshot.LEGACY_DERIVATION_VERSION,
				Timestamp.from(CREATED_AT), Timestamp.from(CREATED_AT));
	}

	private void insertDay(long fieldId) {
		jdbcTemplate.update("""
				INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
				VALUES (?, ?, ?) ON CONFLICT DO NOTHING
				""", fieldId, BOOKING_DATE, Timestamp.from(CREATED_AT));
	}

	private void insertOccupancy(
			long fieldId,
			Long planId,
			Long templateId,
			Instant startAt,
			Instant endAt,
			OccupancySourceType sourceType,
			UUID occupancyId,
			UUID sourceId,
			boolean released) {
		jdbcTemplate.update("""
				INSERT INTO field_slot_occupancies (
				    id, field_id, booking_date, slot_plan_id, slot_template_id,
				    start_at, end_at, source_type, source_id, created_at,
				    created_actor_type, correlation_id, released_at,
				    released_actor_type, release_reason, release_correlation_id)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SYSTEM', ?, ?, ?, ?, ?)
				""", occupancyId, fieldId, BOOKING_DATE, planId, templateId,
				Timestamp.from(startAt), Timestamp.from(endAt), sourceType.name(), sourceId,
				Timestamp.from(CREATED_AT), UUID.randomUUID(),
				released ? Timestamp.from(CREATED_AT.plusSeconds(60)) : null,
				released ? "SYSTEM" : null, released ? "TEST_RELEASE" : null,
				released ? UUID.randomUUID() : null);
	}

	private void insertBookingGeneration(
			long bookingId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			long generation) {
		jdbcTemplate.update("""
				INSERT INTO occupancy_source_generations (
				    occupancy_id, source_id, source_type, generation_number,
				    booking_id, created_at)
				VALUES (?, ?, ?, ?, ?, ?)
				""", occupancyId, sourceId, sourceType.name(), generation,
				bookingId, Timestamp.from(CREATED_AT));
	}

	private void insertOverrideGeneration(
			long overrideId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType,
			long generation) {
		jdbcTemplate.update("""
				INSERT INTO occupancy_source_generations (
				    occupancy_id, source_id, source_type, generation_number,
				    field_slot_override_id, created_at)
				VALUES (?, ?, ?, ?, ?, ?)
				""", occupancyId, sourceId, sourceType.name(), generation,
				overrideId, Timestamp.from(CREATED_AT));
	}

	private void linkBooking(
			long bookingId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		jdbcTemplate.update("""
				UPDATE bookings SET occupancy_id = ?, occupancy_source_id = ?,
				    occupancy_source_type = ? WHERE id = ?
				""", occupancyId, sourceId, sourceType.name(), bookingId);
	}

	private void linkOverride(
			long overrideId,
			UUID occupancyId,
			UUID sourceId,
			OccupancySourceType sourceType) {
		jdbcTemplate.update("""
				UPDATE field_slot_overrides
				SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
				WHERE id = ?
				""", occupancyId, sourceId, sourceType.name(), overrideId);
	}

	private void releaseBooking(Connection connection, LinkedBooking booking) throws Exception {
		Instant releasedAt = CREATED_AT.plusSeconds(120);
		try (PreparedStatement updateBooking = connection.prepareStatement("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = ?, updated_at = ?
				WHERE id = ?
				""")) {
			updateBooking.setTimestamp(1, Timestamp.from(releasedAt));
			updateBooking.setTimestamp(2, Timestamp.from(releasedAt));
			updateBooking.setLong(3, booking.bookingId());
			updateBooking.executeUpdate();
		}
		try (PreparedStatement release = connection.prepareStatement("""
				UPDATE field_slot_occupancies
				SET released_at = ?, released_actor_type = 'SYSTEM',
				    release_reason = 'TEST_CANCEL', release_correlation_id = ?,
				    version = version + 1
				WHERE id = ?
				""")) {
			release.setTimestamp(1, Timestamp.from(releasedAt));
			release.setObject(2, UUID.randomUUID());
			release.setObject(3, booking.occupancyId());
			release.executeUpdate();
		}
	}

	private void replaceOverride(
			Connection connection,
			Fixture fixture,
			LinkedOverride existing,
			int replacementIndex) throws Exception {
		FixedSlotAvailabilityCandidate replacement = fixture.candidates().get(replacementIndex);
		UUID replacementOccupancyId = UUID.randomUUID();
		Instant releasedAt = CREATED_AT.plusSeconds(120);
		try (PreparedStatement release = connection.prepareStatement("""
				UPDATE field_slot_occupancies
				SET released_at = ?, released_actor_type = 'SYSTEM',
				    release_reason = 'TEST_REPLACE', release_correlation_id = ?,
				    version = version + 1 WHERE id = ?
				""")) {
			release.setTimestamp(1, Timestamp.from(releasedAt));
			release.setObject(2, UUID.randomUUID());
			release.setObject(3, existing.occupancyId());
			release.executeUpdate();
		}
		try (PreparedStatement insert = connection.prepareStatement("""
				INSERT INTO field_slot_occupancies (
				    id, field_id, booking_date, slot_plan_id, slot_template_id,
				    start_at, end_at, source_type, source_id, created_at,
				    created_actor_type, correlation_id)
				VALUES (?, ?, ?, ?, ?, ?, ?, 'OWNER_BLOCK', ?, ?, 'SYSTEM', ?)
				""")) {
			insert.setObject(1, replacementOccupancyId);
			insert.setLong(2, fixture.fieldId());
			insert.setObject(3, BOOKING_DATE);
			insert.setLong(4, fixture.planId());
			insert.setLong(5, replacement.slotTemplateId());
			insert.setTimestamp(6, Timestamp.from(replacement.startAt()));
			insert.setTimestamp(7, Timestamp.from(replacement.endAt()));
			insert.setObject(8, existing.sourceId());
			insert.setTimestamp(9, Timestamp.from(releasedAt));
			insert.setObject(10, UUID.randomUUID());
			insert.executeUpdate();
		}
		try (PreparedStatement generation = connection.prepareStatement("""
				INSERT INTO occupancy_source_generations (
				    occupancy_id, source_id, source_type, generation_number,
				    field_slot_override_id, created_at)
				VALUES (?, ?, 'OWNER_BLOCK', 2, ?, ?)
				""")) {
			generation.setObject(1, replacementOccupancyId);
			generation.setObject(2, existing.sourceId());
			generation.setLong(3, existing.overrideId());
			generation.setTimestamp(4, Timestamp.from(releasedAt));
			generation.executeUpdate();
		}
		try (PreparedStatement updateOverride = connection.prepareStatement("""
				UPDATE field_slot_overrides
				SET slot_template_id = ?, occupancy_id = ?,
				    occupancy_source_id = ?, occupancy_source_type = 'OWNER_BLOCK'
				WHERE id = ?
				""")) {
			updateOverride.setLong(1, replacement.slotTemplateId());
			updateOverride.setObject(2, replacementOccupancyId);
			updateOverride.setObject(3, existing.sourceId());
			updateOverride.setLong(4, existing.overrideId());
			updateOverride.executeUpdate();
		}
	}

	private String explainWithSequentialScanDisabled(String sql) {
		List<String> plan = transactionTemplate.execute(status -> {
			jdbcTemplate.execute("SET LOCAL enable_seqscan = off");
			return jdbcTemplate.queryForList("EXPLAIN " + sql, String.class);
		});
		return String.join("\n", plan == null ? List.of() : plan);
	}

	private LocalTime local(Instant instant) {
		return instant.atZone(BookingTemporalSnapshot.BUSINESS_ZONE).toLocalTime();
	}

	private Timestamp timestamp(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

	private record Fixture(
			long customerId,
			long fieldId,
			long planId,
			List<Long> templateIds,
			List<FixedSlotAvailabilityCandidate> candidates) {
	}

	private record LinkedBooking(long bookingId, UUID occupancyId) {
	}

	private record LinkedOverride(long overrideId, UUID occupancyId, UUID sourceId) {
	}
}
