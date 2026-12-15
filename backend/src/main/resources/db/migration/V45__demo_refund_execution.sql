-- Extend V35 without enrolling historical refunds in demo execution.
ALTER TABLE refunds ADD UNIQUE(id,payment_id,amount,method,attempt_reference);
ALTER TABLE payments ADD UNIQUE(id,booking_id,method);

CREATE TABLE demo_refund_intents (
    refund_id BIGINT PRIMARY KEY,
    payment_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    method VARCHAR(30) NOT NULL CHECK(method IN ('MOCK','CASH')),
    amount NUMERIC(14,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND' CHECK(currency='VND'),
    target NUMERIC(14,2) NOT NULL CHECK(target>=amount AND target=trunc(target)),
    intent_key VARCHAR(96) NOT NULL UNIQUE,
    correlation VARCHAR(96) NOT NULL CHECK(btrim(correlation)<>''),
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE(payment_id,correlation),
    UNIQUE(refund_id,method),
    FOREIGN KEY(payment_id,booking_id,method) REFERENCES payments(id,booking_id,method),
    FOREIGN KEY(refund_id,payment_id,amount,method,intent_key)
        REFERENCES refunds(id,payment_id,amount,method,attempt_reference)
);

CREATE TABLE demo_refund_dispatches (
    refund_id BIGINT PRIMARY KEY,
    method VARCHAR(30) NOT NULL DEFAULT 'MOCK' CHECK(method='MOCK'),
    dispatched_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY(refund_id,method) REFERENCES demo_refund_intents(refund_id,method)
);

CREATE TABLE demo_refund_events (
    seq BIGSERIAL UNIQUE NOT NULL,
    event_id UUID PRIMARY KEY,
    refund_id BIGINT NOT NULL,
    method VARCHAR(30) NOT NULL,
    actor_id BIGINT NOT NULL REFERENCES users(id),
    command_key VARCHAR(96) NOT NULL CHECK(command_key ~ '^[A-Za-z0-9_-]{8,96}$'),
    outcome VARCHAR(20) NOT NULL,
    cash_reference VARCHAR(96),
    retry_of UUID UNIQUE,
    observed_at TIMESTAMPTZ NOT NULL,
    UNIQUE(refund_id,command_key),
    UNIQUE(event_id,refund_id),
    FOREIGN KEY(retry_of,refund_id) REFERENCES demo_refund_events(event_id,refund_id),
    FOREIGN KEY(refund_id,method) REFERENCES demo_refund_intents(refund_id,method),
    CHECK((method='MOCK' AND outcome IN ('ACK_SUCCESS','FAILURE','TIMEOUT') AND cash_reference IS NULL)
       OR (method='CASH' AND outcome='CASH_ACK' AND retry_of IS NULL
           AND cash_reference IS NOT NULL AND btrim(cash_reference)<>''))
);
CREATE UNIQUE INDEX demo_refund_first ON demo_refund_events(refund_id) WHERE retry_of IS NULL;
CREATE UNIQUE INDEX demo_refund_success ON demo_refund_events(refund_id) WHERE outcome IN ('ACK_SUCCESS','CASH_ACK');

CREATE TABLE demo_refund_applications (
    event_id UUID PRIMARY KEY REFERENCES demo_refund_events(event_id),
    applied_at TIMESTAMPTZ NOT NULL
);

-- The queue is disposable only after the corresponding effect commits.
CREATE TABLE demo_refund_jobs (
    refund_id BIGINT PRIMARY KEY REFERENCES demo_refund_intents(refund_id),
    event_id UUID UNIQUE,
    due_at TIMESTAMPTZ NOT NULL,
    failures INTEGER NOT NULL DEFAULT 0 CHECK(failures BETWEEN 0 AND 5),
    FOREIGN KEY(event_id,refund_id) REFERENCES demo_refund_events(event_id,refund_id)
);
CREATE INDEX demo_refund_due ON demo_refund_jobs(due_at,refund_id) WHERE failures<5;

CREATE TRIGGER demo_refund_intent_immutable BEFORE UPDATE OR DELETE ON demo_refund_intents
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
CREATE TRIGGER demo_refund_dispatch_immutable BEFORE UPDATE OR DELETE ON demo_refund_dispatches
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
CREATE TRIGGER demo_refund_event_immutable BEFORE UPDATE OR DELETE ON demo_refund_events
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
CREATE TRIGGER demo_refund_application_immutable BEFORE UPDATE OR DELETE ON demo_refund_applications
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();

-- Also fence the older compatibility writer if a payment already has a demo intent.
-- Both application paths acquire the parent payment lock before inserting a refund.
CREATE FUNCTION guard_demo_refund_capacity() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT FROM demo_refund_intents WHERE payment_id=NEW.payment_id)
       AND (SELECT coalesce(sum(amount),0) FROM refunds WHERE payment_id=NEW.payment_id)
            + NEW.amount > NEW.original_paid_amount THEN
        RAISE EXCEPTION 'Demo refund capacity exceeded';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER demo_refund_capacity BEFORE INSERT ON refunds
    FOR EACH ROW EXECUTE FUNCTION guard_demo_refund_capacity();

CREATE FUNCTION guard_demo_refund_effect() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT FROM demo_refund_intents WHERE refund_id=OLD.id) THEN
        IF OLD.status='REFUNDED' OR NEW.provider IS DISTINCT FROM OLD.provider
           OR NEW.reason IS DISTINCT FROM OLD.reason OR NEW.created_at<>OLD.created_at THEN
            RAISE EXCEPTION 'Demo refund provenance and acknowledged effects are immutable';
        END IF;
        IF NEW.status='REFUNDED' AND NOT EXISTS (
            SELECT FROM demo_refund_events e JOIN demo_refund_applications a USING(event_id)
            WHERE e.refund_id=OLD.id AND e.method=NEW.method
              AND e.outcome IN ('ACK_SUCCESS','CASH_ACK')
              AND NEW.evidence_reference=e.method||'-ACK-'||e.event_id
              AND NEW.acknowledged_at=e.observed_at
              AND (e.method='CASH' OR NEW.provider_reference=OLD.attempt_reference)
        ) THEN RAISE EXCEPTION 'Missing demo refund acknowledgement'; END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER demo_refund_effect BEFORE UPDATE ON refunds
    FOR EACH ROW EXECUTE FUNCTION guard_demo_refund_effect();
