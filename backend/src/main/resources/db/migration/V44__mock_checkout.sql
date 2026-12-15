-- Expand the audit allowlist without changing any existing audit rows.
ALTER TABLE booking_status_history ADD CONSTRAINT ck_booking_status_history_source_v44
    CHECK (transition_source IS NULL OR transition_source IN (
        'ONLINE_BOOKING_CREATE', 'OWNER_OFFLINE_BOOKING_CREATE', 'CUSTOMER_CANCEL', 'OWNER_CANCEL',
        'VERIFIED_PAYMENT_CALLBACK', 'PAYMENT_EXPIRATION', 'SYSTEM_COMPLETION',
        'OWNER_OFFLINE_COMPLETION', 'MOCK_PAYMENT_SUCCESS'));
ALTER TABLE booking_status_history DROP CONSTRAINT ck_booking_status_history_source;

ALTER TABLE mock_payment_events ADD UNIQUE(event_id, attempt_id, payment_id, outcome);
ALTER TABLE mock_payment_attempts ADD UNIQUE(attempt_id, payment_id, booking_id);

CREATE TABLE mock_payment_completions (
    event_id UUID PRIMARY KEY,
    attempt_id UUID NOT NULL UNIQUE,
    payment_id BIGINT NOT NULL UNIQUE,
    booking_id BIGINT NOT NULL UNIQUE,
    outcome VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' CHECK(outcome = 'SUCCESS'),
    applied_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY(event_id, attempt_id, payment_id, outcome)
        REFERENCES mock_payment_events(event_id, attempt_id, payment_id, outcome),
    FOREIGN KEY(attempt_id, payment_id, booking_id)
        REFERENCES mock_payment_attempts(attempt_id, payment_id, booking_id)
);
CREATE TRIGGER mock_completions_immutable BEFORE UPDATE OR DELETE ON mock_payment_completions
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
