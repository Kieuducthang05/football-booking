package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.support.TransactionTemplate;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.booking.application.*;
import com.footballbooking.booking.domain.*;
import com.footballbooking.booking.infrastructure.*;
import com.footballbooking.field.domain.*;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.domain.*;
import com.footballbooking.occupancy.infrastructure.*;
import com.footballbooking.payment.application.*;
import com.footballbooking.payment.domain.*;
import com.footballbooking.payment.infrastructure.*;
import com.footballbooking.pricing.domain.*;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.stadium.domain.*;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.*;
import com.footballbooking.user.infrastructure.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;

@SpringBootTest
@Import(BookingAutoCompletionIntegrationTests.TimeConfiguration.class)
class BookingAutoCompletionIntegrationTests extends PostgresIntegrationTest {
	static final Instant CREATED = Instant.parse("2030-01-01T17:00:00Z");
	static final Instant END = Instant.parse("2030-01-01T18:30:00Z");
	static final BigDecimal AMOUNT = new BigDecimal("150000");
	@Autowired JdbcTemplate jdbc;
	@Autowired TransactionTemplate tx;
	@Autowired BookingTransitionService transitions;
	@Autowired BookingAutoCompletionJob job;
	@Autowired BookingCompletionAttemptStore completionAttempts;
	@Autowired MutableClock clock;
	@Autowired MeterRegistry meters;
	@Autowired BookingRepository bookings;
	@Autowired BookingStatusHistoryRepository history;
	@Autowired UserRepository users;
	@Autowired StadiumRepository stadiums;
	@Autowired FieldRepository fields;
	@Autowired FieldSlotPlanRepository plans;
	@Autowired FieldOccupancyDayRepository days;
	@Autowired FieldSlotOccupancyRepository occupancies;
	@Autowired OccupancySourceGenerationRepository generations;
	@Autowired PaymentRepository payments;
	@Autowired RefundRepository refunds;
	@Autowired PaymentAttemptService attempts;
	@Autowired VnPayEventService ipn;
	@Autowired VnPayObservationService observations;
	@Autowired OnlinePaymentEffectRetryJob paymentRetry;

	@BeforeEach void setup() { clean(); clock.at = CREATED; }
	@AfterEach void teardown() { clean(); }
	void clean() {
		for (String table : List.of("booking_status_history", "field_slot_occupancies", "notifications"))
			jdbc.execute("DROP TRIGGER IF EXISTS s2_07_fail ON " + table);
		jdbc.execute("DROP FUNCTION IF EXISTS s2_07_fail()");
		jdbc.execute("TRUNCATE users CASCADE");
	}

	@Test void registeredSpringTaskCompletesDueBookingOnlyOnce(
			@Autowired ScheduledAnnotationBeanPostProcessor scheduler) throws Exception {
		// Spring wraps method tasks for outcome tracking. Keep that wrapper on both runs.
		var tasks = scheduler.getScheduledTasks().stream()
				.map(task -> task.getTask().getRunnable())
				.filter(task -> task.toString().equals(BookingAutoCompletionJob.class.getName() + ".completeDueBookings"))
				.toList();
		assertThat(tasks).hasSize(1);
		Fixture booking = fixture(false);
		clock.at = END;
		var timer = new ThreadPoolTaskScheduler();
		timer.initialize();
		try {
			for (int tick = 0; tick < 2; tick++) {
				timer.schedule(tasks.getFirst(), Instant.now()).get(10, TimeUnit.SECONDS);
				assertCompleted(booking, END, 1);
			}
		} finally {
			timer.shutdown();
		}
		assertThat(jdbc.queryForObject("SELECT outcome FROM booking_completion_attempts WHERE booking_id = ?",
				String.class, booking.id())).isEqualTo("COMPLETED");
	}

	@Test void beforeExactAndAfterEndUseCanonicalInstantAndActualTransitionTime() {
		Fixture first = fixture(false);
		assertThat(first.booking.getBookingDate()).isEqualTo(LocalDate.of(2030, 1, 2));
		assertThat(first.booking.getEndAt()).isEqualTo(END);
		clock.at = END.minusNanos(1);
		job.completeDueBookings();
		assertThat(bookings.findById(first.id()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThatThrownBy(() -> transitions.completeBySystem(first.id(), "before-end"))
				.hasMessageContaining("before endAt");
		clock.at = END;
		job.completeDueBookings();
		assertCompleted(first, END, 1);
		clock.at = CREATED;
		Fixture later = fixture(false);
		clock.at = END.plusSeconds(123);
		job.completeDueBookings();
		assertCompleted(later, clock.at, 1);
	}

	@Test void paidOnlineCompletionPreservesLedgerAndDuplicateSignedIpnFailsClosed() throws Exception {
		Fixture online = fixture(true);
		var event = signed(online);
		assertThat(ipn.processIpn(event).responseCode()).isEqualTo("00");
		String ledger = rows("online_payment_completions");
		String payment = rows("payments");
		String generationsBefore = rows("occupancy_source_generations");
		clock.at = END.plusSeconds(30);
		job.completeDueBookings();
		assertCompleted(online, clock.at, 2);
		assertThat(ipn.processIpn(event).responseCode()).isEqualTo("99");
		var distinct = new LinkedHashMap<>(event);
		distinct.remove("vnp_SecureHash"); distinct.put("vnp_BankCode", "NCB"); sign(distinct);
		assertThat(ipn.processIpn(distinct).responseCode()).isEqualTo("99");
		paymentRetry.retryPending();
		assertThat(rows("online_payment_completions")).isEqualTo(ledger);
		assertThat(rows("payments")).isEqualTo(payment);
		assertThat(rows("occupancy_source_generations")).isEqualTo(generationsBefore);
		assertThat(jdbc.queryForObject("SELECT effect_status FROM payment_provider_events WHERE effect_status = 'PENDING_S2_03'", String.class)).isEqualTo("PENDING_S2_03");
		assertCompleted(online, clock.at, 2);
	}

	@Test void unpaidReviewAndUnresolvedRefundEvidenceCannotBlockOrBeChangedByCompletion() {
		for (String state : List.of("UNPAID", "NEEDS_REVIEW", "REFUND_PENDING", "REFUND_FAILED", "REFUND_NEEDS_REVIEW")) {
			clock.at = CREATED;
			Fixture fixture = fixture(false);
			if (state.equals("NEEDS_REVIEW")) jdbc.update("UPDATE payments SET status = 'NEEDS_REVIEW', failed_reason = 'Unresolved financial review' WHERE id = ?", fixture.paymentId);
			if (state.startsWith("REFUND")) tx.executeWithoutResult(s -> {
				Payment payment = payments.findById(fixture.paymentId).orElseThrow();
				payment.markPaid("cash-evidence-" + fixture.id(), CREATED);
				payments.saveAndFlush(payment);
				Refund refund = Refund.createPending(payment, new BigDecimal("50000"), "refund-" + fixture.id(), "Unresolved obligation", CREATED);
				if (state.equals("REFUND_FAILED")) refund.markFailed("No acknowledgment");
				if (state.equals("REFUND_NEEDS_REVIEW")) refund.markNeedsReview("Unknown outcome");
				refunds.saveAndFlush(refund);
			});
			String paymentBefore = rows("payments"); String refundBefore = rows("refunds");
			clock.at = END;
			job.completeDueBookings();
			assertCompleted(fixture, END, 1);
			assertThat(rows("payments")).isEqualTo(paymentBefore);
			assertThat(rows("refunds")).isEqualTo(refundBefore);
		}
	}

	@Test void onlinePaymentReviewRemainsUnresolvedAfterCompletion() throws Exception {
		Fixture fixture = fixture(true); ipn.processIpn(signed(fixture));
		// Model can persist review but does not yet expose recovery/dispute commands.
		jdbc.update("UPDATE payments SET status = 'NEEDS_REVIEW', failed_reason = 'Unresolved financial review' WHERE id = ?", fixture.paymentId);
		String payment = rows("payments"), ledger = rows("online_payment_completions");
		clock.at = END; job.completeDueBookings();
		assertCompleted(fixture, END, 2);
		assertThat(rows("payments")).isEqualTo(payment); assertThat(rows("online_payment_completions")).isEqualTo(ledger);
	}

	@Test void duplicateRunsAndConcurrentWorkersPublishAndReleaseOnlyOnce() throws Exception {
		Fixture fixture = fixture(false); clock.at = END;
		race(() -> { job.completeDueBookings(); return null; }, () -> { job.completeDueBookings(); return null; });
		String occupancy = rows("field_slot_occupancies");
		job.completeDueBookings();
		assertThat(transitions.completeDueBySystem(fixture.id(), "repeat-command").changed()).isFalse();
		assertThat(rows("field_slot_occupancies")).isEqualTo(occupancy);
		assertCompleted(fixture, END, 1);
	}

	@Test void concurrentManualAndSystemCompletionShareGuardAndAtomicRelease() throws Exception {
		Fixture fixture = fixture(false); clock.at = END;
		race(() -> transitions.completeOfflineByOwner(fixture.id(), fixture.ownerId, "owner-command"),
				() -> transitions.completeBySystem(fixture.id(), "system-command"));
		assertCompleted(fixture, END, 1);
		assertThat(history.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.id()).getFirst().getActorType())
				.isIn(BookingTransitionActor.SYSTEM, BookingTransitionActor.OWNER);
	}

	@Test void concurrentDistinctSystemCommandsCreateOneTransition() throws Exception {
		Fixture fixture = fixture(false); clock.at = END;
		race(() -> transitions.completeBySystem(fixture.id(), "first"), () -> transitions.completeBySystem(fixture.id(), "second"));
		assertCompleted(fixture, END, 1);
	}

	@Test void ownerCannotCompleteOnlineOrForeignBookingEvenAfterSystemCompletion() throws Exception {
		Fixture online = fixture(true); ipn.processIpn(signed(online)); clock.at = END;
		assertThatThrownBy(() -> transitions.completeOfflineByOwner(online.id(), online.ownerId, "owner-online"))
				.hasMessageContaining("offline cash");
		// A CASH row is not permission to act on canonical ONLINE_BOOKING source.
		tx.executeWithoutResult(s -> payments.saveAndFlush(Payment.create(bookings.findById(online.id()).orElseThrow(), AMOUNT, PaymentMethod.CASH, "CASH-ON-ONLINE")));
		assertThatThrownBy(() -> transitions.completeOfflineByOwner(online.id(), online.ownerId, "owner-online-with-cash"))
				.isInstanceOf(com.footballbooking.common.exception.BusinessException.class)
				.extracting(e -> ((com.footballbooking.common.exception.BusinessException)e).getCode()).isEqualTo("BOOKING_STATUS_TRANSITION_NOT_ALLOWED");
		transitions.completeBySystem(online.id(), "system");
		assertThatThrownBy(() -> transitions.completeOfflineByOwner(online.id(), online.ownerId, "owner-replay"))
				.isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		assertThatThrownBy(() -> transitions.completeOfflineByOwner(online.id(), -1L, "foreign-owner"))
				.hasMessageContaining("not found");
		assertCompleted(online, END, 2);
	}

	@Test void historyFailureRollsBackAndRetryRotatesWithoutLosingOtherBooking() {
		Fixture broken = fixture(false); Fixture healthy = fixture(false); clock.at = END;
		failOn("booking_status_history", "NEW.booking_id = " + broken.id());
		job.completeDueBookings();
		assertPending(broken);
		assertCompleted(healthy, END, 1);
		assertThat(jdbc.queryForObject("SELECT outcome FROM booking_completion_attempts WHERE booking_id = ?", String.class, broken.id())).isEqualTo("FAILED");
		dropFailure("booking_status_history");
		job.completeDueBookings(); assertPending(broken);
		clock.at = END.plusSeconds(60);
		job.completeDueBookings(); assertCompleted(broken, clock.at, 1);
	}

	@Test void occupancyReleaseFailureRollsBackHistoryTimestampAndPublicationThenRetrySucceeds() {
		Fixture fixture = fixture(false); clock.at = END;
		failOn("field_slot_occupancies", "NEW.released_at IS NOT NULL");
		assertThatThrownBy(() -> transitions.completeBySystem(fixture.id(), "release-fails")).isInstanceOf(RuntimeException.class);
		assertPending(fixture);
		dropFailure("field_slot_occupancies");
		transitions.completeBySystem(fixture.id(), "retry"); assertCompleted(fixture, END, 1);
	}

	@Test void synchronousPublicationFailureRollsBackAllBusinessEffects() {
		Fixture fixture = fixture(false); clock.at = END;
		failOn("notifications", "NEW.type = 'BOOKING_COMPLETED'");
		assertThatThrownBy(() -> transitions.completeBySystem(fixture.id(), "publish-fails")).isInstanceOf(RuntimeException.class);
		assertPending(fixture);
		dropFailure("notifications");
		job.completeDueBookings(); assertCompleted(fixture, END, 1);
	}

	@Test void crashAfterBusinessCommitBeforeAttemptMetadataIsHarmlessOnRerun() {
		Fixture fixture = fixture(false); clock.at = END;
		transitions.completeBySystem(fixture.id(), "committed-before-worker-audit");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM booking_completion_attempts", Integer.class)).isZero();
		job.completeDueBookings();
		assertCompleted(fixture, END, 1);
	}

	@Test void finiteBatchAndDurableRetryRotationDoNotStarveHealthyRows() {
		Fixture bad = fixture(false); Fixture good = fixture(false);
		jdbc.execute("ALTER TABLE field_occupancy_days DISABLE TRIGGER ALL");
        try { jdbc.update("DELETE FROM field_occupancy_days WHERE field_id = ?", bad.booking.getField().getId()); }
        finally { jdbc.execute("ALTER TABLE field_occupancy_days ENABLE TRIGGER ALL"); }
		clock.at = END;
		var tiny = new BookingAutoCompletionJob(jdbc, transitions, clock, meters, completionAttempts, 1, Duration.ofSeconds(60));
		tiny.completeDueBookings(); assertPending(bad); assertPending(good);
		tiny.completeDueBookings(); assertCompleted(good, END, 1);
		assertThat(jdbc.queryForObject("SELECT reason_code FROM booking_completion_attempts WHERE booking_id = ?", String.class, bad.id())).isEqualTo("BOOKING_COMPLETION_DAY_MISSING");
	}

	@Test void legacyUnknownTimeAndMissingOccupancyRemainObservableWithoutRepair() {
		Fixture fixture = fixture(false);
		Long unknown = jdbc.queryForObject("""
				INSERT INTO bookings (booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
				VALUES ('BK-UNKNOWN-TIME',?,?,DATE '2030-01-02',TIME '02:30',TIME '03:30',150000,150000,'CONFIRMED','Customer','+84901234567') RETURNING id
				""", Long.class, fixture.booking.getCustomer().getId(), fixture.booking.getField().getId());
		clock.at = END;
		job.completeDueBookings();
		assertThat(jdbc.queryForObject("SELECT reason_code FROM booking_completion_attempts WHERE booking_id = ?", String.class, unknown)).isEqualTo("BOOKING_TIME_REQUIRES_REVIEW");
		assertThat(bookings.findById(unknown).orElseThrow().getEndAt()).isNull();
		assertThat(bookings.findById(unknown).orElseThrow().getCompletedAt()).isNull();
		assertThat(bookings.findById(unknown).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(history.findAllByBookingIdOrderByCreatedAtAscIdAsc(unknown)).isEmpty();
		assertThat(occupancies.count()).isEqualTo(1);
	}

	@Test void authoritativeLegacyWithoutCanonicalClaimIsSkippedAndNeverFabricated() {
		Fixture fixture = fixture(false);
		Long legacyId = tx.execute(s -> {
			var field = fields.findById(fixture.booking.getField().getId()).orElseThrow();
			var customer = users.findById(fixture.booking.getCustomer().getId()).orElseThrow();
			var legacy = Booking.createLegacySnapshot("BK-LEGACY-NO-CLAIM", customer, field, LocalDate.of(2030,1,2),
					LocalTime.of(2,30), LocalTime.of(3,30), AMOUNT, AMOUNT, CREATED, "Customer", "+84901234567", null);
			bookings.saveAndFlush(legacy);
			jdbc.update("UPDATE bookings SET status = 'CONFIRMED' WHERE id = ?", legacy.getId());
			return legacy.getId();
		});
		clock.at = END.plusSeconds(7200); job.completeDueBookings();
		assertThat(jdbc.queryForObject("SELECT reason_code FROM booking_completion_attempts WHERE booking_id = ?", String.class, legacyId)).isEqualTo("BOOKING_COMPLETION_OCCUPANCY_MISSING");
		assertThat(bookings.findById(legacyId).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(history.findAllByBookingIdOrderByCreatedAtAscIdAsc(legacyId)).isEmpty();
		assertThat(occupancies.count()).isEqualTo(1);
	}

	@Test void completedClaimReleasesCanonicalConflictForNewBookingWithoutRewritingGeneration() {
		Fixture fixture = fixture(false); clock.at = END;
		String generation = rows("occupancy_source_generations");
		transitions.completeBySystem(fixture.id(), "free-slot");
		tx.executeWithoutResult(s -> {
			var old = occupancies.findById(fixture.occupancyId).orElseThrow();
			var replacement = Booking.createOfflineFixedSlot("BK-REBOOK", users.findById(fixture.booking.getCustomer().getId()).orElseThrow(),
					old.getField(), old.getBookingDate(), old.getSlotTemplate(), LocalTime.of(0,30), LocalTime.of(1,30), 60, AMOUNT, CREATED,
					"Customer", "+84901234567", null);
			bookings.saveAndFlush(replacement);
			UUID source = UUID.randomUUID();
			var claim = FieldSlotOccupancy.fixedSlot(UUID.randomUUID(), old.getField(), old.getBookingDate(), old.getSlotPlan(), old.getSlotTemplate(),
					old.getStartAt(), old.getEndAt(), OccupancySourceType.OFFLINE_BOOKING, source, END, OccupancyActorType.SYSTEM, null, UUID.randomUUID());
			occupancies.saveAndFlush(claim);
			generations.saveAndFlush(OccupancySourceGeneration.create(claim.getId(), source, OccupancySourceType.OFFLINE_BOOKING, 1,
					OccupancySourceAggregate.booking(replacement.getId()), END));
			replacement.attachOccupancy(OccupancyReference.booking(claim.getId(), source, OccupancySourceType.OFFLINE_BOOKING)); bookings.saveAndFlush(replacement);
		});
		assertThat(jdbc.queryForObject("SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL", Integer.class)).isEqualTo(1);
		assertThat(rows("occupancy_source_generations")).contains(generation.substring(1, generation.length() - 1));
		transitions.completeBySystem(fixture.id(), "replay-old");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL", Integer.class)).isEqualTo(1);
	}

	@Test void duplicateIpnAndCompletionRaceCannotReviveOrReleaseOtherClaim() throws Exception {
		Fixture online = fixture(true); var event = signed(online);
		ipn.processIpn(event); clock.at = END;
		var result = race(() -> ipn.processIpn(event).responseCode(), () -> transitions.completeBySystem(online.id(), "race"));
		assertThat(result.getFirst()).isIn("02", "99");
		assertCompleted(online, END, 2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isEqualTo(1);
	}

	@Test void firstVerifiedPaymentAndWorkerRaceCompleteOnNextRunWithoutReapplication() throws Exception {
		Fixture online = fixture(true); var event = signed(online); clock.at = END;
		race(() -> ipn.processIpn(event), () -> { job.completeDueBookings(); return null; });
		job.completeDueBookings();
		assertCompleted(online, END, 2);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isEqualTo(1);
	}

	@Test void dayGuardIsAcquiredBeforeWaitingForBookingLockAndStateIsReread() throws Exception {
		Fixture fixture = fixture(false); clock.at = END;
		try (var executor = Executors.newFixedThreadPool(2)) {
			CountDownLatch locked = new CountDownLatch(1), release = new CountDownLatch(1);
			var holder = executor.submit(() -> tx.execute(s -> { bookings.findByIdForUpdate(fixture.id()); locked.countDown(); await(release); return null; }));
			assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
			var completion = executor.submit(() -> transitions.completeBySystem(fixture.id(), "lock-order"));
			try {
				// Wait for the processor's real PostgreSQL lock, not an arbitrary thread sleep.
				long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
				while (jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'", Integer.class) == 0 && System.nanoTime() < deadline) Thread.onSpinWait();
				assertThatThrownBy(() -> tx.execute(s -> jdbc.queryForList("SELECT * FROM field_occupancy_days WHERE field_id = ? AND booking_date = ? FOR UPDATE NOWAIT",
						fixture.booking.getField().getId(), fixture.booking.getBookingDate()))).isInstanceOf(RuntimeException.class);
			} finally { release.countDown(); }
			holder.get(20, TimeUnit.SECONDS); completion.get(20, TimeUnit.SECONDS);
		}
		assertCompleted(fixture, END, 1);
	}

	@Test void lockTimeoutRollsBackOneBookingAndRetriesAfterLockIsReleased() throws Exception {
		Fixture blocked = fixture(false); Fixture healthy = fixture(false); clock.at = END;
		try (var executor = Executors.newSingleThreadExecutor()) {
			CountDownLatch locked = new CountDownLatch(1), release = new CountDownLatch(1);
			var holder = executor.submit(() -> tx.execute(s -> {
				days.findByIdForUpdate(new FieldOccupancyDayId(blocked.booking.getField().getId(), blocked.booking.getBookingDate()));
				locked.countDown(); await(release); return null;
			}));
			assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
			try {
				job.completeDueBookings(); assertPending(blocked); assertCompleted(healthy, END, 1);
				assertThat(jdbc.queryForObject("SELECT outcome FROM booking_completion_attempts WHERE booking_id = ?", String.class, blocked.id())).isEqualTo("RETRY");
			} finally { release.countDown(); }
			holder.get(20, TimeUnit.SECONDS);
		}
		clock.at = END.plusSeconds(60); job.completeDueBookings(); assertCompleted(blocked, clock.at, 1);
	}

	@Test void attemptMetadataLockFailureIsBoundedAndDoesNotStopRemainingBatch() throws Exception {
		Fixture blocked = fixture(false); Fixture healthy = fixture(false); clock.at = END;
		completionAttempts.record(blocked.id(), CREATED, "SKIPPED", "TEST_PRIOR_ATTEMPT");
		double failuresBefore = meters.counter("booking.completion.metadata.failures").count();
		try (var executor = Executors.newSingleThreadExecutor()) {
			CountDownLatch locked = new CountDownLatch(1), release = new CountDownLatch(1);
			var holder = executor.submit(() -> tx.execute(s -> {
				jdbc.queryForList("SELECT * FROM booking_completion_attempts WHERE booking_id = ? FOR UPDATE", blocked.id());
				locked.countDown(); await(release); return null;
			}));
			assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
			try {
				job.completeDueBookings(); assertCompleted(blocked, END, 1); assertCompleted(healthy, END, 1);
				assertThat(meters.counter("booking.completion.metadata.failures").count()).isEqualTo(failuresBefore + 1);
				assertThat(jdbc.queryForObject("SELECT attempt_count FROM booking_completion_attempts WHERE booking_id = ?", Long.class, blocked.id())).isEqualTo(1L);
			} finally { release.countDown(); }
			holder.get(20, TimeUnit.SECONDS);
		}
		job.completeDueBookings(); assertCompleted(blocked, END, 1);
	}

	Fixture fixture(boolean online) {
		return tx.execute(s -> {
			String suffix = UUID.randomUUID().toString();
			User owner = User.createCustomer("owner-" + suffix + "@example.com", null, "hash", "Owner"); owner.changeRole(UserRole.OWNER); users.saveAndFlush(owner);
			User customer = users.saveAndFlush(User.createCustomer("customer-" + suffix + "@example.com", null, "hash", "Customer"));
			Stadium stadium = stadiums.saveAndFlush(Stadium.create(owner, "Completion", null, "Address", "Ward", "District", "City", "+84901234567", StadiumStatus.ACTIVE));
			Field field = fields.saveAndFlush(Field.create(stadium, "Field", FieldType.FIVE_A_SIDE, null, null));
			LocalDate date = LocalDate.of(2030,1,2);
			FieldSlotPlan plan = FieldSlotPlan.createDraft(field, "Completion plan", 60, 0, LocalTime.of(0,30), LocalTime.of(3,30), date.minusDays(1), date.plusDays(1));
			plan.replaceDays(Set.of(date.getDayOfWeek())); plan.replaceTemplates(List.of(new FieldSlotPlan.TemplateDefinition(LocalTime.of(0,30), AMOUNT, true, 0))); plan.publish(); plans.saveAndFlush(plan);
			var template = plan.getTemplates().getFirst();
			var policy = ProvenancedCancellationPolicySnapshot.nativeSnapshot(new CancellationPolicySnapshot(1,1L,1L,List.of(CancellationPolicyTierSnapshot.of(0, BigDecimal.ZERO))));
			Booking booking = online ? Booking.createOnlineFixedSlot("BK-" + suffix.substring(0, 20), customer, field, date, template, LocalTime.of(0,30), LocalTime.of(1,30), 60, AMOUNT, policy, UUID.randomUUID(), "a".repeat(64), CREATED, "Customer", "+84901234567", null)
					: Booking.createOfflineFixedSlot("BK-" + suffix.substring(0, 20), customer, field, date, template, LocalTime.of(0,30), LocalTime.of(1,30), 60, AMOUNT, CREATED, "Customer", "+84901234567", null);
			bookings.saveAndFlush(booking); days.insertIfAbsent(field.getId(), date, CREATED);
			var type = online ? OccupancySourceType.ONLINE_BOOKING : OccupancySourceType.OFFLINE_BOOKING;
			UUID source = UUID.randomUUID();
			var claim = FieldSlotOccupancy.fixedSlot(UUID.randomUUID(), field, date, plan, template, booking.getStartAt(), booking.getEndAt(), type, source, CREATED, OccupancyActorType.SYSTEM, null, UUID.randomUUID()); occupancies.saveAndFlush(claim);
			generations.saveAndFlush(OccupancySourceGeneration.create(claim.getId(), source, type, 1, OccupancySourceAggregate.booking(booking.getId()), CREATED));
			booking.attachOccupancy(OccupancyReference.booking(claim.getId(), source, type)); bookings.saveAndFlush(booking);
			Payment payment = payments.saveAndFlush(Payment.create(booking, AMOUNT, online ? PaymentMethod.VNPAY : PaymentMethod.CASH, "PAY-" + suffix));
			String reference = online ? attempts.createInitialAttempt(payment, "127.0.0.1").getMerchantTransactionReference() : null;
			return new Fixture(booking, owner.getId(), payment.getId(), claim.getId(), reference);
		});
	}
	void assertCompleted(Fixture fixture, Instant completedAt, int historyCount) {
		var booking = bookings.findById(fixture.id()).orElseThrow();
		assertThat(booking.getStatus()).isEqualTo(BookingStatus.COMPLETED); assertThat(booking.getCompletedAt()).isEqualTo(completedAt);
		assertThat(occupancies.findById(fixture.occupancyId).orElseThrow().getReleasedAt()).isEqualTo(completedAt);
		assertThat(history.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.id())).hasSize(historyCount);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE reference_id = ? AND type = 'BOOKING_COMPLETED'", Integer.class, fixture.id())).isEqualTo(1);
	}
	void assertPending(Fixture fixture) {
		var booking = bookings.findById(fixture.id()).orElseThrow(); assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED); assertThat(booking.getCompletedAt()).isNull();
		assertThat(occupancies.findById(fixture.occupancyId).orElseThrow().isActive()).isTrue(); assertThat(history.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.id())).isEmpty();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'BOOKING_COMPLETED' AND reference_id = ?", Integer.class, fixture.id())).isZero();
	}
	String rows(String table) { return jdbc.queryForObject("SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY to_jsonb(t)::text), '[]'::jsonb)::text FROM " + table + " t", String.class); }
	void failOn(String table, String condition) {
		jdbc.execute("CREATE FUNCTION s2_07_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF " + condition + " THEN RAISE EXCEPTION 'injected completion failure' USING ERRCODE = '23514'; END IF; RETURN NEW; END; $$");
		jdbc.execute("CREATE TRIGGER s2_07_fail BEFORE INSERT OR UPDATE ON " + table + " FOR EACH ROW EXECUTE FUNCTION s2_07_fail()");
	}
	void dropFailure(String table) { jdbc.execute("DROP TRIGGER s2_07_fail ON " + table); jdbc.execute("DROP FUNCTION s2_07_fail()"); }
	Map<String,String> signed(Fixture fixture) throws Exception {
		Map<String,String> values = new LinkedHashMap<>(); values.put("vnp_TmnCode", "TEST0001"); values.put("vnp_TxnRef", fixture.reference); values.put("vnp_Amount", "15000000"); values.put("vnp_CurrCode", "VND"); values.put("vnp_TransactionNo", "900" + fixture.paymentId); values.put("vnp_ResponseCode", "00"); values.put("vnp_TransactionStatus", "00"); values.put("vnp_PayDate", "20300102001000"); sign(values); return values;
	}
	void sign(Map<String,String> values) throws Exception {
		String canonical = new TreeMap<>(values).entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
		Mac mac = Mac.getInstance("HmacSHA512"); mac.init(new SecretKeySpec("test-only-vnpay-signing-secret-at-least-32-bytes".getBytes(StandardCharsets.UTF_8), "HmacSHA512")); values.put("vnp_SecureHash", HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8))));
	}
	<T,U> List<Object> race(Callable<T> first, Callable<U> second) throws Exception {
		try (var executor = Executors.newFixedThreadPool(2)) {
			CountDownLatch start = new CountDownLatch(1); var a = executor.submit(() -> { start.await(); return first.call(); }); var b = executor.submit(() -> { start.await(); return second.call(); }); start.countDown();
			return Arrays.asList(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
		}
	}
	static void await(CountDownLatch latch) { try { if (!latch.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("Timeout"); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); } }
	record Fixture(Booking booking, Long ownerId, Long paymentId, UUID occupancyId, String reference) { Long id() { return booking.getId(); } }
	static class MutableClock extends Clock {
		volatile Instant at = CREATED;
		public ZoneId getZone() { return ZoneOffset.UTC; }
		public Clock withZone(ZoneId zone) { return Clock.fixed(at, zone); }
		public Instant instant() { return at; }
	}
	@TestConfiguration static class TimeConfiguration { @Bean @Primary MutableClock completionTestClock() { return new MutableClock(); } }
}
