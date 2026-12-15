-- S2-07: technical retry rotation only; no legacy backfill or financial effect.
CREATE TABLE booking_completion_attempts (
    booking_id BIGINT PRIMARY KEY REFERENCES bookings(id) ON DELETE CASCADE,
    last_attempt_at TIMESTAMPTZ NOT NULL,
    outcome VARCHAR(20) NOT NULL CHECK (outcome IN ('COMPLETED', 'SKIPPED', 'RETRY', 'FAILED')),
    reason_code VARCHAR(96) NOT NULL,
    attempt_count BIGINT NOT NULL DEFAULT 1 CHECK (attempt_count > 0)
);

CREATE INDEX idx_bookings_completion_due ON bookings (end_at, id)
    WHERE status = 'CONFIRMED';
