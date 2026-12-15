package com.footballbooking.booking.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.occupancy.infrastructure.OccupancyDatabaseFailureClassifier;
import io.micrometer.core.instrument.MeterRegistry;

/** Finite discovery batch; each proxied transition owns an independent transaction. */
@Component
public class BookingAutoCompletionJob {
	private static final Logger log = LoggerFactory.getLogger(BookingAutoCompletionJob.class);
	private final JdbcTemplate jdbc;
	private final BookingTransitionService transitions;
	private final Clock clock;
	private final MeterRegistry meters;
	private final int batchSize;
	private final Duration retryDelay;
	private final BookingCompletionAttemptStore attempts;

	public BookingAutoCompletionJob(JdbcTemplate jdbc, BookingTransitionService transitions,
			Clock clock, MeterRegistry meters,
			BookingCompletionAttemptStore attempts,
			@Value("${app.booking.completion.batch-size:100}") int batchSize,
			@Value("${app.booking.completion.retry-delay:60s}") Duration retryDelay) {
		if (batchSize < 1 || batchSize > 1000 || retryDelay.isNegative() || retryDelay.isZero())
			throw new IllegalArgumentException("Completion requires batch size 1..1000 and positive retry delay");
		this.jdbc = jdbc; this.transitions = transitions; this.clock = clock;
		this.meters = meters; this.batchSize = batchSize; this.retryDelay = retryDelay;
		this.attempts = attempts;
	}

	@Scheduled(fixedDelayString = "${app.booking.completion.delay-ms:60000}",
			initialDelayString = "${app.booking.completion.delay-ms:60000}")
	public void completeDueBookings() {
		var now = clock.instant();
		var ids = jdbc.query("""
				SELECT b.id FROM bookings b LEFT JOIN booking_completion_attempts a ON a.booking_id = b.id
				WHERE b.status = 'CONFIRMED' AND (b.end_at <= ? OR b.end_at IS NULL)
				AND (a.last_attempt_at IS NULL OR a.last_attempt_at <= ?)
				ORDER BY a.last_attempt_at NULLS FIRST, b.end_at NULLS FIRST, b.id LIMIT ?
				""", (rs, n) -> rs.getLong(1), Timestamp.from(now.truncatedTo(ChronoUnit.MICROS)),
				Timestamp.from(now.minus(retryDelay).truncatedTo(ChronoUnit.MICROS)), batchSize);
		for (Long id : ids) {
			String outcome;
			String reason;
			try {
				var result = transitions.completeDueBySystem(id, "AUTO-COMPLETION-" + UUID.randomUUID());
				outcome = result.changed() ? "COMPLETED" : "SKIPPED";
				reason = result.changed() ? "BOOKING_END_REACHED" : "ALREADY_COMPLETED";
			}
			catch (BusinessException exception) {
				outcome = "SKIPPED"; reason = exception.getCode();
			}
			catch (RuntimeException exception) {
				outcome = OccupancyDatabaseFailureClassifier.classify(exception).isPresent() ? "RETRY" : "FAILED";
				reason = outcome.equals("RETRY") ? "DATABASE_LOCK_RETRY" : "COMPLETION_TRANSACTION_FAILED";
			}
			meters.counter("booking.completion.attempts", "outcome", outcome, "reason", reason).increment();
			if (!outcome.equals("COMPLETED")) log.warn("Booking completion bookingId={} outcome={} reason={}", id, outcome, reason);
			else log.info("Booking completion bookingId={} outcome={}", id, outcome);
			try {
				// Separate technical metadata transaction after business commit/rollback.
				attempts.record(id, clock.instant(), outcome, reason);
			}
			catch (RuntimeException exception) {
				meters.counter("booking.completion.metadata.failures").increment();
				log.error("Booking completion attempt metadata failed bookingId={}", id);
			}
		}
	}
}
