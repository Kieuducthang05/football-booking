package com.footballbooking.occupancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.occupancy.application.OccupancyClaim;
import com.footballbooking.occupancy.application.OccupancyCommandOutcome;
import com.footballbooking.occupancy.application.OccupancyKey;
import com.footballbooking.occupancy.application.ReleaseOccupancyCommand;
import com.footballbooking.occupancy.application.ReleaseOccupancyWork;
import com.footballbooking.occupancy.application.ReplaceOccupancyCommand;
import com.footballbooking.occupancy.application.ReplaceOccupancyWork;
import com.footballbooking.occupancy.application.ReserveOccupancyCommand;
import com.footballbooking.occupancy.application.ReserveOccupancyWork;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;

@SpringBootTest
class UnifiedOccupancyCommandIntegrationTests extends PostgresIntegrationTest {

	private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final LocalDate DATE_ONE = LocalDate.of(2035, 1, 1);
	private static final LocalDate DATE_TWO = LocalDate.of(2035, 1, 2);

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UnifiedOccupancyCommandService commandService;

	@BeforeEach
	@AfterEach
	void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
	}

	@Test
	void reserveReleaseReactivationAndRetriesKeepStableGenerations() {
		Fixture fixture = createFixture();
		long overrideId = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID sourceId = UUID.randomUUID();
		ReserveOccupancyCommand reserve = reserveCommand(
				overrideId, sourceId, UUID.randomUUID(), UUID.randomUUID());

		var first = commandService.reserve(
				reserve,
				new OverrideReserveWork(overrideId, fixture.targetOne(DATE_ONE), false));
		var replay = commandService.reserve(
				reserve,
				new OverrideReserveWork(overrideId, fixture.targetOne(DATE_ONE), false));

		assertThat(first.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(replay.outcome()).isEqualTo(OccupancyCommandOutcome.REPLAYED);
		assertThat(activeOccupancyCount(fixture.fieldOne(), DATE_ONE)).isOne();
		assertThat(generationCount(overrideId)).isOne();

		ReleaseOccupancyCommand release = releaseCommand(
				overrideId, sourceId, first.occupancyId(), UUID.randomUUID());
		var released = commandService.release(release, new OverrideReleaseWork(overrideId));
		var releaseReplay = commandService.release(release, new OverrideReleaseWork(overrideId));

		assertThat(released.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(releaseReplay.outcome()).isEqualTo(OccupancyCommandOutcome.REPLAYED);
		assertThat(activeOccupancyCount(fixture.fieldOne(), DATE_ONE)).isZero();

		ReserveOccupancyCommand reactivate = reserveCommand(
				overrideId, sourceId, UUID.randomUUID(), UUID.randomUUID());
		var second = commandService.reserve(
				reactivate,
				new OverrideReserveWork(overrideId, fixture.targetOne(DATE_ONE), false));

		assertThat(second.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(second.occupancyId()).isNotEqualTo(first.occupancyId());
		assertThat(generationRows(overrideId)).containsExactly(
				"1:" + first.occupancyId() + ":false",
				"2:" + second.occupancyId() + ":true");
		assertThat(currentOverrideOccupancy(overrideId)).isEqualTo(second.occupancyId());
	}

	@Test
	void replacePreservesAggregateAndSourceIdentityAndConflictRollsBackOldClaim() {
		Fixture fixture = createFixture();
		long overrideId = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID sourceId = UUID.randomUUID();
		var initial = commandService.reserve(
				reserveCommand(overrideId, sourceId, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(overrideId, fixture.targetOne(DATE_ONE), false));

		ReplaceOccupancyCommand replace = replaceCommand(
				overrideId, sourceId, initial.occupancyId(), UUID.randomUUID(), UUID.randomUUID());
		Target movedTarget = fixture.targetTwo(DATE_TWO);
		var replaced = commandService.replace(
				replace,
				new OverrideReplaceWork(overrideId, movedTarget, List.of(movedTarget.key()), false));
		var replay = commandService.replace(
				replace,
				new OverrideReplaceWork(overrideId, movedTarget, List.of(movedTarget.key()), false));

		assertThat(replaced.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(replay.outcome()).isEqualTo(OccupancyCommandOutcome.REPLAYED);
		assertThat(generationRows(overrideId)).containsExactly(
				"1:" + initial.occupancyId() + ":false",
				"2:" + replaced.occupancyId() + ":true");
		assertThat(sourceIds(overrideId)).containsExactly(sourceId.toString());

		long competingOverride = insertOverride(
				fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID competingSource = UUID.randomUUID();
		var competing = commandService.reserve(
				reserveCommand(
						competingOverride, competingSource, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(
						competingOverride, fixture.targetOne(DATE_ONE), false));

		ReplaceOccupancyCommand conflictingReplace = replaceCommand(
				overrideId, sourceId, replaced.occupancyId(),
				UUID.randomUUID(), UUID.randomUUID());
		assertThatThrownBy(() -> commandService.replace(
				conflictingReplace,
				new OverrideReplaceWork(
						overrideId, fixture.targetOne(DATE_ONE),
						List.of(fixture.targetOne(DATE_ONE).key()), false)))
				.isInstanceOfSatisfying(BusinessException.class,
						exception -> assertThat(exception.getCode())
								.isEqualTo("SLOT_OCCUPANCY_CONFLICT"));

		assertThat(currentOverrideOccupancy(overrideId)).isEqualTo(replaced.occupancyId());
		assertThat(isActive(replaced.occupancyId())).isTrue();
		assertThat(isActive(competing.occupancyId())).isTrue();
		assertThat(generationCount(overrideId)).isEqualTo(2);
	}

	@Test
	void bookingB100ReplacementKeepsBothGenerationsAttributedToTheSameBooking() {
		Fixture fixture = createFixture();
		long bookingId = insertBooking(fixture, "B100");
		UUID sourceId = UUID.randomUUID();
		var first = commandService.reserve(
				new ReserveOccupancyCommand(
						UUID.randomUUID(), sourceId, OccupancySourceType.ONLINE_BOOKING,
						OccupancyActorType.SYSTEM, null, UUID.randomUUID()),
				new BookingReserveWork(bookingId));

		UUID replacementId = UUID.randomUUID();
		var replacement = commandService.replace(
				new ReplaceOccupancyCommand(
						first.occupancyId(), OccupancySourceType.ONLINE_BOOKING,
						replacementId, sourceId, OccupancySourceType.ONLINE_BOOKING,
						OccupancySourceAggregate.booking(bookingId),
						OccupancyActorType.SYSTEM, null,
						"B100 occupancy replacement", UUID.randomUUID()),
				new BookingReplaceWork(bookingId));

		assertThat(replacement.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(currentBookingOccupancy(bookingId)).isEqualTo(replacementId);
		assertThat(bookingGenerationRows(bookingId)).containsExactly(
				"1:" + first.occupancyId() + ":" + sourceId + ":false",
				"2:" + replacementId + ":" + sourceId + ":true");
	}

	@Test
	void injectedDomainFailureRollsBackOccupancyAndGeneration() {
		Fixture fixture = createFixture();
		long overrideId = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID occupancyId = UUID.randomUUID();
		ReserveOccupancyCommand command = reserveCommand(
				overrideId, UUID.randomUUID(), occupancyId, UUID.randomUUID());

		assertThatThrownBy(() -> commandService.reserve(
				command,
				new OverrideReserveWork(overrideId, fixture.targetOne(DATE_ONE), true)))
				.isInstanceOf(InjectedFailure.class);

		assertThat(rowCount("field_slot_occupancies", "id", occupancyId)).isZero();
		assertThat(rowCount("occupancy_source_generations", "occupancy_id", occupancyId))
				.isZero();
		assertThat(currentOverrideOccupancy(overrideId)).isNull();
		assertThat(overrideStatus(overrideId)).isEqualTo("AVAILABLE");
	}

	@Test
	void reserveCanCreateItsDomainAggregateAfterTheDayGuardInsideTheBoundary() {
		Fixture fixture = createFixture();
		UUID sourceId = UUID.randomUUID();
		UUID occupancyId = UUID.randomUUID();
		CreatingOverrideReserveWork work = new CreatingOverrideReserveWork(
				fixture.targetOne(DATE_ONE));

		var result = commandService.reserve(
				new ReserveOccupancyCommand(
						occupancyId, sourceId, OccupancySourceType.OWNER_BLOCK,
						OccupancyActorType.SYSTEM, null, UUID.randomUUID()),
				work);

		assertThat(result.outcome()).isEqualTo(OccupancyCommandOutcome.APPLIED);
		assertThat(work.overrideId()).isPositive();
		assertThat(currentOverrideOccupancy(work.overrideId())).isEqualTo(occupancyId);
		assertThat(generationCount(work.overrideId())).isOne();
	}

	@Test
	void concurrentReserveSameSlotAllowsExactlyOneCommand() throws Exception {
		Fixture fixture = createFixture();
		long firstBooking = insertBooking(
				fixture, "BK-S1-04-RESERVE-A", "CANCELLED");
		long secondBooking = insertBooking(
				fixture, "BK-S1-04-RESERVE-B", "CANCELLED");
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> first = executor.submit(() -> concurrentBookingReserve(
					ready, start, firstBooking));
			Future<Boolean> second = executor.submit(() -> concurrentBookingReserve(
					ready, start, secondBooking));
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(first.get(20, TimeUnit.SECONDS))
					.isNotEqualTo(second.get(20, TimeUnit.SECONDS));
		}

		assertThat(activeOccupancyCount(fixture.fieldOne(), DATE_ONE)).isOne();
		assertThat(jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM occupancy_source_generations", Integer.class)).isOne();
	}

	@Test
	void concurrentReserveAndReleaseLeaveAConsistentFinalOwner() throws Exception {
		Fixture fixture = createFixture();
		long existingOverride = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID sourceId = UUID.randomUUID();
		var existing = commandService.reserve(
				reserveCommand(existingOverride, sourceId, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(existingOverride, fixture.targetOne(DATE_ONE), false));
		long contender = insertBooking(fixture, "BK-S1-04-RELEASE-CONTENDER");
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> reserve = executor.submit(() -> concurrentBookingReserve(
					ready, start, contender));
			Future<Boolean> release = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				commandService.release(
						releaseCommand(existingOverride, sourceId, existing.occupancyId(), UUID.randomUUID()),
						new OverrideReleaseWork(existingOverride));
				return true;
			});
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(release.get(20, TimeUnit.SECONDS)).isTrue();
			reserve.get(20, TimeUnit.SECONDS);
		}

		assertThat(isActive(existing.occupancyId())).isFalse();
		assertThat(activeOccupancyCount(fixture.fieldOne(), DATE_ONE)).isBetween(0, 1);
		assertThat(orphanGenerationCount()).isZero();
	}

	@Test
	void concurrentReserveAndReplaceSerializeOnTheTargetDay() throws Exception {
		Fixture fixture = createFixture();
		long movingOverride = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		UUID movingSource = UUID.randomUUID();
		var existing = commandService.reserve(
				reserveCommand(movingOverride, movingSource, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(movingOverride, fixture.targetOne(DATE_ONE), false));
		long contender = insertOverride(fixture.fieldTwo(), DATE_TWO, fixture.templateTwo());
		Target target = fixture.targetTwo(DATE_TWO);
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> reserve = executor.submit(() -> concurrentReserve(
					ready, start, contender, target));
			Future<Boolean> replace = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				try {
					commandService.replace(
							replaceCommand(
									movingOverride, movingSource, existing.occupancyId(),
									UUID.randomUUID(), UUID.randomUUID()),
							new OverrideReplaceWork(
									movingOverride, target, List.of(target.key()), false));
					return true;
				}
				catch (BusinessException expectedConflict) {
					assertThat(expectedConflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
					return false;
				}
			});
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(reserve.get(20, TimeUnit.SECONDS))
					.isNotEqualTo(replace.get(20, TimeUnit.SECONDS));
		}

		assertThat(activeOccupancyCount(fixture.fieldTwo(), DATE_TWO)).isOne();
		assertThat(orphanGenerationCount()).isZero();
	}

	@Test
	void oppositeMultiKeyInputOrdersDoNotDeadlockOrLeavePartialReplacement()
			throws Exception {
		Fixture fixture = createFixture();
		long firstOverride = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		long secondOverride = insertOverride(fixture.fieldTwo(), DATE_ONE, fixture.templateTwo());
		UUID firstSource = UUID.randomUUID();
		UUID secondSource = UUID.randomUUID();
		var first = commandService.reserve(
				reserveCommand(firstOverride, firstSource, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(firstOverride, fixture.targetOne(DATE_ONE), false));
		var second = commandService.reserve(
				reserveCommand(secondOverride, secondSource, UUID.randomUUID(), UUID.randomUUID()),
				new OverrideReserveWork(secondOverride, fixture.targetTwo(DATE_ONE), false));
		OccupancyKey keyOne = fixture.targetOne(DATE_ONE).key();
		OccupancyKey keyTwo = fixture.targetTwo(DATE_ONE).key();
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> firstAttempt = executor.submit(() -> concurrentReplace(
					ready, start,
					replaceCommand(firstOverride, firstSource, first.occupancyId(),
							UUID.randomUUID(), UUID.randomUUID()),
					new OverrideReplaceWork(
							firstOverride, fixture.targetTwo(DATE_ONE),
							List.of(keyTwo, keyOne), false)));
			Future<Boolean> secondAttempt = executor.submit(() -> concurrentReplace(
					ready, start,
					replaceCommand(secondOverride, secondSource, second.occupancyId(),
							UUID.randomUUID(), UUID.randomUUID()),
					new OverrideReplaceWork(
							secondOverride, fixture.targetOne(DATE_ONE),
							List.of(keyOne, keyTwo), false)));
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(firstAttempt.get(20, TimeUnit.SECONDS)).isFalse();
			assertThat(secondAttempt.get(20, TimeUnit.SECONDS)).isFalse();
		}

		assertThat(isActive(first.occupancyId())).isTrue();
		assertThat(isActive(second.occupancyId())).isTrue();
		assertThat(currentOverrideOccupancy(firstOverride)).isEqualTo(first.occupancyId());
		assertThat(currentOverrideOccupancy(secondOverride)).isEqualTo(second.occupancyId());
		assertThat(generationCount(firstOverride)).isOne();
		assertThat(generationCount(secondOverride)).isOne();
	}

	@Test
	void bookingAndOwnerBlockRaceThroughTheSameBoundary() throws Exception {
		Fixture fixture = createFixture();
		long bookingId = insertBooking(fixture, "BK-S1-04-RACE");
		long overrideId = insertOverride(fixture.fieldOne(), DATE_ONE, fixture.templateOne());
		CountDownLatch ready = new CountDownLatch(2);
		CountDownLatch start = new CountDownLatch(1);

		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<Boolean> booking = executor.submit(() -> {
				ready.countDown();
				start.await(10, TimeUnit.SECONDS);
				try {
					commandService.reserve(
							new ReserveOccupancyCommand(
									UUID.randomUUID(), UUID.randomUUID(),
									OccupancySourceType.ONLINE_BOOKING,
									OccupancyActorType.SYSTEM, null, UUID.randomUUID()),
							new BookingReserveWork(bookingId));
					return true;
				}
				catch (BusinessException expectedConflict) {
					return false;
				}
			});
			Future<Boolean> block = executor.submit(() -> concurrentReserve(
					ready, start, overrideId, fixture.targetOne(DATE_ONE)));
			assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			start.countDown();
			assertThat(booking.get(20, TimeUnit.SECONDS))
					.isNotEqualTo(block.get(20, TimeUnit.SECONDS));
		}

		assertThat(activeOccupancyCount(fixture.fieldOne(), DATE_ONE)).isOne();
		assertThat(orphanGenerationCount()).isZero();
	}

	private boolean concurrentReserve(
			CountDownLatch ready,
			CountDownLatch start,
			long overrideId,
			Target target) throws Exception {
		ready.countDown();
		start.await(10, TimeUnit.SECONDS);
		try {
			commandService.reserve(
					reserveCommand(
							overrideId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
					new OverrideReserveWork(overrideId, target, false));
			return true;
		}
		catch (BusinessException expectedConflict) {
			assertThat(expectedConflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
			return false;
		}
	}

	private boolean concurrentBookingReserve(
			CountDownLatch ready,
			CountDownLatch start,
			long bookingId) throws Exception {
		ready.countDown();
		start.await(10, TimeUnit.SECONDS);
		try {
			commandService.reserve(
					new ReserveOccupancyCommand(
							UUID.randomUUID(), UUID.randomUUID(),
							OccupancySourceType.ONLINE_BOOKING,
							OccupancyActorType.SYSTEM, null, UUID.randomUUID()),
					new BookingReserveWork(bookingId));
			return true;
		}
		catch (BusinessException expectedConflict) {
			assertThat(expectedConflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
			return false;
		}
	}

	private boolean concurrentReplace(
			CountDownLatch ready,
			CountDownLatch start,
			ReplaceOccupancyCommand command,
			OverrideReplaceWork work) throws Exception {
		ready.countDown();
		start.await(10, TimeUnit.SECONDS);
		try {
			commandService.replace(command, work);
			return true;
		}
		catch (BusinessException expectedConflict) {
			assertThat(expectedConflict.getCode()).isEqualTo("SLOT_OCCUPANCY_CONFLICT");
			return false;
		}
	}

	private ReserveOccupancyCommand reserveCommand(
			long overrideId,
			UUID sourceId,
			UUID occupancyId,
			UUID correlationId) {
		return new ReserveOccupancyCommand(
				occupancyId, sourceId, OccupancySourceType.OWNER_BLOCK,
				OccupancyActorType.SYSTEM, null, correlationId);
	}

	private ReleaseOccupancyCommand releaseCommand(
			long overrideId,
			UUID sourceId,
			UUID occupancyId,
			UUID correlationId) {
		return new ReleaseOccupancyCommand(
				occupancyId, sourceId, OccupancySourceType.OWNER_BLOCK,
				OccupancySourceAggregate.override(overrideId),
				OccupancyActorType.SYSTEM, null, "S1-04 test release", correlationId);
	}

	private ReplaceOccupancyCommand replaceCommand(
			long overrideId,
			UUID sourceId,
			UUID expectedOccupancyId,
			UUID replacementOccupancyId,
			UUID correlationId) {
		return new ReplaceOccupancyCommand(
				expectedOccupancyId, OccupancySourceType.OWNER_BLOCK,
				replacementOccupancyId, sourceId, OccupancySourceType.OWNER_BLOCK,
				OccupancySourceAggregate.override(overrideId), OccupancyActorType.SYSTEM,
				null, "S1-04 replacement", correlationId);
	}

	private Fixture createFixture() {
		String token = UUID.randomUUID().toString();
		long ownerId = jdbcTemplate.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, role, status)
				VALUES (?, 'hash', 'S1-04 Owner', 'OWNER', 'ACTIVE') RETURNING id
				""", Long.class, "s1-04-owner-" + token + "@example.com");
		long customerId = jdbcTemplate.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, role, status)
				VALUES (?, 'hash', 'S1-04 Customer', 'CUSTOMER', 'ACTIVE') RETURNING id
				""", Long.class, "s1-04-customer-" + token + "@example.com");
		long stadiumId = jdbcTemplate.queryForObject("""
				INSERT INTO stadiums (owner_id, name, address, city, phone, status)
				VALUES (?, 'S1-04 Stadium', '1 Command Street', 'Ho Chi Minh City',
				        '+84901234567', 'ACTIVE') RETURNING id
				""", Long.class, ownerId);
		long fieldOne = insertField(stadiumId, "Command Field One");
		long fieldTwo = insertField(stadiumId, "Command Field Two");
		long planOne = insertPlan(fieldOne, "Command Plan One");
		long planTwo = insertPlan(fieldTwo, "Command Plan Two");
		long templateOne = insertTemplate(planOne);
		long templateTwo = insertTemplate(planTwo);
		return new Fixture(
				customerId, fieldOne, fieldTwo, planOne, planTwo, templateOne, templateTwo);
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
				    slot_plan_id, start_time, end_time, price_amount, is_bookable, display_order)
				VALUES (?, TIME '18:00', TIME '19:00', 100000, TRUE, 0) RETURNING id
				""", Long.class, planId);
	}

	private long insertOverride(long fieldId, LocalDate date, long templateId) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO field_slot_overrides (
				    field_id, specific_date, override_scope, slot_template_id,
				    availability_status, reason)
				VALUES (?, ?, 'SLOT', ?, 'AVAILABLE', 'S1-04 command fixture') RETURNING id
				""", Long.class, fieldId, date, templateId);
	}

	private long insertBooking(Fixture fixture, String code) {
		return insertBooking(fixture, code, "CONFIRMED");
	}

	private long insertBooking(Fixture fixture, String code, String status) {
		Instant start = at(fixture.targetOne(DATE_ONE).date(), LocalTime.of(18, 0));
		Instant end = at(fixture.targetOne(DATE_ONE).date(), LocalTime.of(19, 0));
		Instant createdAt = Instant.parse("2034-12-01T00:00:00Z");
		return jdbcTemplate.queryForObject("""
				INSERT INTO bookings (
				    booking_code, customer_id, field_id, booking_date,
				    start_time, end_time, unit_price, total_price, status,
				    contact_name, contact_phone, pricing_mode, slot_template_id,
				    slot_duration_minutes, fixed_slot_price,
				    booking_price_amount, gross_amount, snapshot_currency,
				    financial_snapshot_provenance, cancellation_policy_snapshot_provenance,
				    start_at, end_at, temporal_snapshot_provenance, created_at, updated_at)
				VALUES (?, ?, ?, ?, TIME '18:00', TIME '19:00', 100000, 100000, ?,
				        'S1-04 Customer', '+84901234567', 'FIXED_SLOT', ?, 60, 100000,
				        100000, 100000, 'VND', 'NATIVE', 'LEGACY_UNKNOWN',
				        ?, ?, 'NATIVE', ?, ?) RETURNING id
				""", Long.class,
				code, fixture.customerId(), fixture.fieldOne(), DATE_ONE, status,
				fixture.templateOne(), Timestamp.from(start), Timestamp.from(end),
				Timestamp.from(createdAt), Timestamp.from(createdAt));
	}

	private int activeOccupancyCount(long fieldId, LocalDate date) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM field_slot_occupancies
				WHERE field_id = ? AND booking_date = ? AND released_at IS NULL
				""", Integer.class, fieldId, date);
	}

	private int generationCount(long overrideId) {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM occupancy_source_generations
				WHERE field_slot_override_id = ?
				""", Integer.class, overrideId);
	}

	private List<String> generationRows(long overrideId) {
		return jdbcTemplate.queryForList("""
				SELECT generation_number || ':' || generation.occupancy_id || ':'
				       || (occupancy.released_at IS NULL)::text
				FROM occupancy_source_generations generation
				JOIN field_slot_occupancies occupancy ON occupancy.id = generation.occupancy_id
				WHERE generation.field_slot_override_id = ?
				ORDER BY generation_number
				""", String.class, overrideId);
	}

	private List<String> sourceIds(long overrideId) {
		return jdbcTemplate.queryForList("""
				SELECT DISTINCT source_id::text FROM occupancy_source_generations
				WHERE field_slot_override_id = ?
				""", String.class, overrideId);
	}

	private List<String> bookingGenerationRows(long bookingId) {
		return jdbcTemplate.queryForList("""
				SELECT generation_number || ':' || generation.occupancy_id || ':'
				       || generation.source_id || ':'
				       || (occupancy.released_at IS NULL)::text
				FROM occupancy_source_generations generation
				JOIN field_slot_occupancies occupancy ON occupancy.id = generation.occupancy_id
				WHERE generation.booking_id = ?
				ORDER BY generation_number
				""", String.class, bookingId);
	}

	private UUID currentBookingOccupancy(long bookingId) {
		return jdbcTemplate.queryForObject(
				"SELECT occupancy_id FROM bookings WHERE id = ?", UUID.class, bookingId);
	}

	private UUID currentOverrideOccupancy(long overrideId) {
		return jdbcTemplate.query("""
				SELECT occupancy_id FROM field_slot_overrides WHERE id = ?
				""", resultSet -> resultSet.next()
						? resultSet.getObject("occupancy_id", UUID.class)
						: null, overrideId);
	}

	private String overrideStatus(long overrideId) {
		return jdbcTemplate.queryForObject(
				"SELECT availability_status FROM field_slot_overrides WHERE id = ?",
				String.class, overrideId);
	}

	private boolean isActive(UUID occupancyId) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
				SELECT released_at IS NULL FROM field_slot_occupancies WHERE id = ?
				""", Boolean.class, occupancyId));
	}

	private int orphanGenerationCount() {
		return jdbcTemplate.queryForObject("""
				SELECT COUNT(*) FROM occupancy_source_generations generation
				LEFT JOIN field_slot_occupancies occupancy ON occupancy.id = generation.occupancy_id
				WHERE occupancy.id IS NULL
				""", Integer.class);
	}

	private int rowCount(String table, String column, UUID id) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?",
				Integer.class, id);
	}

	private Instant at(LocalDate date, LocalTime time) {
		return date.atTime(time).atZone(BUSINESS_ZONE).toInstant();
	}

	private OccupancyClaim claim(Target target) {
		return new OccupancyClaim(
				target.fieldId(), target.date(), target.planId(), target.templateId(),
				at(target.date(), LocalTime.of(18, 0)),
				at(target.date(), LocalTime.of(19, 0)));
	}

	private OverrideState lockOverride(long overrideId) {
		return jdbcTemplate.queryForObject("""
				SELECT occupancy_id, occupancy_source_id, occupancy_source_type
				FROM field_slot_overrides WHERE id = ? FOR UPDATE
				""", this::mapOverrideState, overrideId);
	}

	private OverrideState mapOverrideState(ResultSet resultSet, int row) throws SQLException {
		return new OverrideState(
				resultSet.getObject("occupancy_id", UUID.class),
				resultSet.getObject("occupancy_source_id", UUID.class),
				resultSet.getString("occupancy_source_type"));
	}

	private final class OverrideReserveWork implements ReserveOccupancyWork<String> {
		private final long overrideId;
		private final Target target;
		private final boolean failAfterUpdate;
		private OverrideState state;

		private OverrideReserveWork(long overrideId, Target target, boolean failAfterUpdate) {
			this.overrideId = overrideId;
			this.target = target;
			this.failAfterUpdate = failAfterUpdate;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() { return List.of(target.key()); }

		@Override
		public void lockAndReread() { state = lockOverride(overrideId); }

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.override(overrideId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(state.occupancyId());
		}

		@Override
		public OccupancyClaim authoritativeClaim() { return claim(target); }

		@Override
		public void apply(OccupancyReference reference) {
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET field_id = ?, specific_date = ?, override_scope = 'SLOT',
					    slot_template_id = ?, availability_status = 'BLOCKED',
					    occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", target.fieldId(), target.date(), target.templateId(),
					reference.getOccupancyId(), reference.getSourceId(),
					reference.getSourceType().name(), overrideId);
			if (failAfterUpdate) {
				throw new InjectedFailure();
			}
		}

		@Override
		public String result() { return overrideStatus(overrideId); }
	}

	private final class CreatingOverrideReserveWork implements ReserveOccupancyWork<String> {
		private final Target target;
		private long overrideId;

		private CreatingOverrideReserveWork(Target target) { this.target = target; }

		@Override
		public Collection<OccupancyKey> lockKeys() { return List.of(target.key()); }

		@Override
		public void lockAndReread() {
			overrideId = insertOverride(target.fieldId(), target.date(), target.templateId());
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			if (overrideId < 1) {
				throw new IllegalStateException("override has not been created");
			}
			return OccupancySourceAggregate.override(overrideId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() { return Optional.empty(); }

		@Override
		public OccupancyClaim authoritativeClaim() { return claim(target); }

		@Override
		public void apply(OccupancyReference reference) {
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET availability_status = 'BLOCKED', occupancy_id = ?,
					    occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", reference.getOccupancyId(), reference.getSourceId(),
					reference.getSourceType().name(), overrideId);
		}

		@Override
		public String result() { return overrideStatus(overrideId); }

		private long overrideId() { return overrideId; }
	}

	private final class OverrideReleaseWork implements ReleaseOccupancyWork<String> {
		private final long overrideId;
		private OverrideState state;

		private OverrideReleaseWork(long overrideId) { this.overrideId = overrideId; }

		@Override
		public void lockAndReread() { state = lockOverride(overrideId); }

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(state.occupancyId());
		}

		@Override
		public void apply(OccupancyReference reference) {
			jdbcTemplate.update("""
					UPDATE field_slot_overrides SET availability_status = 'AVAILABLE'
					WHERE id = ? AND occupancy_id = ?
					""", overrideId, reference.getOccupancyId());
		}

		@Override
		public String result() { return overrideStatus(overrideId); }
	}

	private final class OverrideReplaceWork implements ReplaceOccupancyWork<String> {
		private final long overrideId;
		private final Target target;
		private final List<OccupancyKey> inputKeys;
		private final boolean failAfterUpdate;
		private OverrideState state;

		private OverrideReplaceWork(
				long overrideId,
				Target target,
				List<OccupancyKey> inputKeys,
				boolean failAfterUpdate) {
			this.overrideId = overrideId;
			this.target = target;
			this.inputKeys = inputKeys;
			this.failAfterUpdate = failAfterUpdate;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() { return inputKeys; }

		@Override
		public void lockAndReread() { state = lockOverride(overrideId); }

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(state.occupancyId());
		}

		@Override
		public OccupancyClaim authoritativeReplacement() { return claim(target); }

		@Override
		public void apply(OccupancyReference expected, OccupancyReference replacement) {
			if (!expected.getOccupancyId().equals(state.occupancyId())) {
				throw new IllegalStateException("stale override work state");
			}
			jdbcTemplate.update("""
					UPDATE field_slot_overrides
					SET field_id = ?, specific_date = ?, override_scope = 'SLOT',
					    slot_template_id = ?, availability_status = 'BLOCKED',
					    occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ? AND occupancy_id = ?
					""", target.fieldId(), target.date(), target.templateId(),
					replacement.getOccupancyId(), replacement.getSourceId(),
					replacement.getSourceType().name(), overrideId, expected.getOccupancyId());
			if (failAfterUpdate) {
				throw new InjectedFailure();
			}
		}

		@Override
		public String result() { return overrideStatus(overrideId); }
	}

	private final class BookingReserveWork implements ReserveOccupancyWork<String> {
		private final long bookingId;
		private UUID currentOccupancyId;
		private OccupancyClaim authoritativeClaim;

		private BookingReserveWork(long bookingId) { this.bookingId = bookingId; }

		@Override
		public Collection<OccupancyKey> lockKeys() {
			Map<String, Object> booking = jdbcTemplate.queryForMap("""
					SELECT field_id, booking_date FROM bookings WHERE id = ?
					""", bookingId);
			Object bookingDate = booking.get("booking_date");
			LocalDate date = bookingDate instanceof LocalDate localDate
					? localDate
					: ((java.sql.Date) bookingDate).toLocalDate();
			return List.of(new OccupancyKey(
					((Number) booking.get("field_id")).longValue(),
					date));
		}

		@Override
		public void lockAndReread() {
			jdbcTemplate.query("""
					SELECT booking.occupancy_id, booking.field_id, booking.booking_date,
					       template.slot_plan_id, booking.slot_template_id,
					       booking.start_at, booking.end_at
					FROM bookings booking
					JOIN field_slot_templates template ON template.id = booking.slot_template_id
					WHERE booking.id = ? FOR UPDATE OF booking
					""", resultSet -> {
				if (!resultSet.next()) throw new IllegalStateException("booking missing");
				currentOccupancyId = resultSet.getObject("occupancy_id", UUID.class);
				authoritativeClaim = new OccupancyClaim(
						resultSet.getLong("field_id"), resultSet.getObject("booking_date", LocalDate.class),
						resultSet.getLong("slot_plan_id"), resultSet.getLong("slot_template_id"),
						resultSet.getTimestamp("start_at").toInstant(),
						resultSet.getTimestamp("end_at").toInstant());
				return null;
			}, bookingId);
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.booking(bookingId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(currentOccupancyId);
		}

		@Override
		public OccupancyClaim authoritativeClaim() { return authoritativeClaim; }

		@Override
		public void apply(OccupancyReference reference) {
			jdbcTemplate.update("""
					UPDATE bookings
					SET status = 'CONFIRMED', occupancy_id = ?,
					    occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ?
					""", reference.getOccupancyId(), reference.getSourceId(),
					reference.getSourceType().name(), bookingId);
		}

		@Override
		public String result() {
			return jdbcTemplate.queryForObject(
					"SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
		}
	}

	private final class BookingReplaceWork implements ReplaceOccupancyWork<String> {
		private final long bookingId;
		private UUID currentOccupancyId;
		private OccupancyClaim authoritativeClaim;

		private BookingReplaceWork(long bookingId) { this.bookingId = bookingId; }

		@Override
		public Collection<OccupancyKey> lockKeys() {
			Map<String, Object> booking = jdbcTemplate.queryForMap("""
					SELECT field_id, booking_date FROM bookings WHERE id = ?
					""", bookingId);
			Object bookingDate = booking.get("booking_date");
			LocalDate date = bookingDate instanceof LocalDate localDate
					? localDate
					: ((java.sql.Date) bookingDate).toLocalDate();
			return List.of(new OccupancyKey(
					((Number) booking.get("field_id")).longValue(), date));
		}

		@Override
		public void lockAndReread() {
			jdbcTemplate.query("""
					SELECT booking.occupancy_id, booking.field_id, booking.booking_date,
					       template.slot_plan_id, booking.slot_template_id,
					       booking.start_at, booking.end_at
					FROM bookings booking
					JOIN field_slot_templates template ON template.id = booking.slot_template_id
					WHERE booking.id = ? FOR UPDATE OF booking
					""", resultSet -> {
				if (!resultSet.next()) throw new IllegalStateException("booking missing");
				currentOccupancyId = resultSet.getObject("occupancy_id", UUID.class);
				authoritativeClaim = new OccupancyClaim(
						resultSet.getLong("field_id"),
						resultSet.getObject("booking_date", LocalDate.class),
						resultSet.getLong("slot_plan_id"),
						resultSet.getLong("slot_template_id"),
						resultSet.getTimestamp("start_at").toInstant(),
						resultSet.getTimestamp("end_at").toInstant());
				return null;
			}, bookingId);
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.ofNullable(currentOccupancyId);
		}

		@Override
		public OccupancyClaim authoritativeReplacement() { return authoritativeClaim; }

		@Override
		public void apply(OccupancyReference expected, OccupancyReference replacement) {
			if (!expected.getOccupancyId().equals(currentOccupancyId)) {
				throw new IllegalStateException("stale booking work state");
			}
			jdbcTemplate.update("""
					UPDATE bookings
					SET occupancy_id = ?, occupancy_source_id = ?, occupancy_source_type = ?
					WHERE id = ? AND occupancy_id = ?
					""", replacement.getOccupancyId(), replacement.getSourceId(),
					replacement.getSourceType().name(), bookingId,
					expected.getOccupancyId());
		}

		@Override
		public String result() {
			return jdbcTemplate.queryForObject(
					"SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
		}
	}

	private record Fixture(
			long customerId,
			long fieldOne,
			long fieldTwo,
			long planOne,
			long planTwo,
			long templateOne,
			long templateTwo) {
		Target targetOne(LocalDate date) {
			return new Target(fieldOne, date, planOne, templateOne);
		}

		Target targetTwo(LocalDate date) {
			return new Target(fieldTwo, date, planTwo, templateTwo);
		}
	}

	private record Target(long fieldId, LocalDate date, long planId, long templateId) {
		OccupancyKey key() { return new OccupancyKey(fieldId, date); }
	}

	private record OverrideState(UUID occupancyId, UUID sourceId, String sourceType) {
	}

	private static final class InjectedFailure extends RuntimeException {
	}
}
