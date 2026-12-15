CREATE INDEX idx_demo_expiry_due ON bookings(expires_at,id)
    WHERE status='PENDING_PAYMENT' AND occupancy_source_type='ONLINE_BOOKING';

CREATE TABLE booking_expiry_retries (
    booking_id BIGINT PRIMARY KEY REFERENCES bookings(id),
    failures INTEGER NOT NULL CHECK(failures BETWEEN 1 AND 5),
    due_at TIMESTAMPTZ NOT NULL
);

-- Follow-up receipts reference an existing simulated charge, never a new attempt.
CREATE TABLE mock_payment_callbacks (
    sequence_number BIGSERIAL UNIQUE NOT NULL,
    event_id UUID PRIMARY KEY,
    attempt_id UUID NOT NULL,
    payment_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    command_key VARCHAR(96) NOT NULL CHECK(command_key ~ '^[A-Za-z0-9_-]{8,96}$'),
    outcome VARCHAR(20) NOT NULL CHECK(outcome IN ('SUCCESS','FAILURE','TIMEOUT')),
    effect_status VARCHAR(30) NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL,
    UNIQUE(payment_id,command_key),
    FOREIGN KEY(attempt_id,payment_id,booking_id)
        REFERENCES mock_payment_attempts(attempt_id,payment_id,booking_id),
    CHECK ((outcome='SUCCESS' AND effect_status IN ('APPLIED','ALREADY_APPLIED','NEEDS_REVIEW'))
        OR (outcome<>'SUCCESS' AND effect_status='NOT_APPLIED'))
);
CREATE UNIQUE INDEX uk_mock_callback_applied ON mock_payment_callbacks(payment_id)
    WHERE effect_status='APPLIED';
CREATE TRIGGER mock_callbacks_immutable BEFORE UPDATE OR DELETE ON mock_payment_callbacks
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();

CREATE VIEW mock_applied_charges AS
    SELECT booking_id,payment_id,attempt_id,event_id FROM mock_payment_completions
    UNION ALL
    SELECT booking_id,payment_id,attempt_id,event_id FROM mock_payment_callbacks WHERE effect_status='APPLIED';
