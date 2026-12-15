package com.footballbooking.booking.application;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Technical metadata only, after the business transaction has returned. */
@Component
public class BookingCompletionAttemptStore {
	private final JdbcTemplate jdbc;
	private final Duration lockTimeout;

	public BookingCompletionAttemptStore(JdbcTemplate jdbc,
			@Value("${app.booking.completion.lock-timeout:5s}") Duration lockTimeout) {
		if (lockTimeout.toMillis() < 1) throw new IllegalArgumentException("Completion lock timeout must be positive");
		this.jdbc = jdbc; this.lockTimeout = lockTimeout;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(Long bookingId, Instant at, String outcome, String reason) {
		// The FK/UPSERT can also wait on another worker's booking/audit lock.
		jdbc.queryForObject("SELECT set_config('lock_timeout', ?, true)", String.class, Long.toString(lockTimeout.toMillis()));
		jdbc.update("""
				INSERT INTO booking_completion_attempts (booking_id, last_attempt_at, outcome, reason_code)
				VALUES (?, ?, ?, ?) ON CONFLICT (booking_id) DO UPDATE SET
				last_attempt_at = GREATEST(booking_completion_attempts.last_attempt_at, EXCLUDED.last_attempt_at),
				outcome = EXCLUDED.outcome, reason_code = EXCLUDED.reason_code,
				attempt_count = booking_completion_attempts.attempt_count + 1
				""", bookingId, Timestamp.from(at), outcome, reason);
	}
}
