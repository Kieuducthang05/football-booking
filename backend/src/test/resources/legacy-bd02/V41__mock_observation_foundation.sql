-- Additive provenance expansion; VNPay attempt/event tables retain VNPay-only checks.
ALTER TABLE payments DROP CONSTRAINT ck_payments_method, DROP CONSTRAINT ck_payments_provider;
ALTER TABLE payments ADD CONSTRAINT ck_payments_method CHECK(method IN ('CASH','BANK_TRANSFER','VNPAY','MOMO','MOCK')),
    ADD CONSTRAINT ck_payments_provider CHECK(provider IS NULL OR provider IN ('BANK_TRANSFER','VNPAY','MOMO','MOCK'));
ALTER TABLE refunds DROP CONSTRAINT ck_refunds_method, DROP CONSTRAINT ck_refunds_provider;
ALTER TABLE refunds ADD CONSTRAINT ck_refunds_method CHECK(method IN ('CASH','BANK_TRANSFER','VNPAY','MOMO','MOCK')),
    ADD CONSTRAINT ck_refunds_provider CHECK(provider IS NULL OR provider IN ('BANK_TRANSFER','VNPAY','MOMO','MOCK'));

ALTER TABLE payments ADD CONSTRAINT uk_payments_mock_identity UNIQUE(id,booking_id,amount,method,provider);
ALTER TABLE bookings ADD CONSTRAINT uk_bookings_mock_customer UNIQUE(id,customer_id);
CREATE TABLE mock_payment_attempts (
    sequence_number BIGSERIAL NOT NULL UNIQUE,
    attempt_id UUID PRIMARY KEY,
    payment_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK(amount>0 AND amount=trunc(amount)),
    method VARCHAR(30) NOT NULL DEFAULT 'MOCK' CHECK(method='MOCK'),
    provider VARCHAR(30) NOT NULL DEFAULT 'MOCK' CHECK(provider='MOCK'),
    currency VARCHAR(3) NOT NULL DEFAULT 'VND' CHECK(currency='VND'),
    customer_id BIGINT NOT NULL REFERENCES users(id),
    command_key VARCHAR(96) NOT NULL CHECK(command_key ~ '^[A-Za-z0-9_-]{8,96}$'),
    retry_of UUID,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE(payment_id,command_key),
    UNIQUE(attempt_id,payment_id),
    UNIQUE(retry_of),
    FOREIGN KEY(retry_of,payment_id) REFERENCES mock_payment_attempts(attempt_id,payment_id),
    FOREIGN KEY(payment_id,booking_id,amount,method,provider) REFERENCES payments(id,booking_id,amount,method,provider),
    FOREIGN KEY(booking_id,customer_id) REFERENCES bookings(id,customer_id)
);
CREATE TABLE mock_payment_events (
    event_id UUID PRIMARY KEY,
    attempt_id UUID NOT NULL UNIQUE,
    payment_id BIGINT NOT NULL,
    outcome VARCHAR(20) NOT NULL CHECK(outcome IN ('SUCCESS','FAILURE','TIMEOUT')),
    provenance VARCHAR(20) NOT NULL DEFAULT 'MOCK' CHECK(provenance='MOCK'),
    effect_status VARCHAR(30) NOT NULL DEFAULT 'NOT_APPLIED' CHECK(effect_status='NOT_APPLIED'),
    observed_at TIMESTAMPTZ NOT NULL,
    FOREIGN KEY(attempt_id,payment_id) REFERENCES mock_payment_attempts(attempt_id,payment_id)
);
CREATE FUNCTION reject_mock_evidence_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'MOCK attempt/event evidence is immutable'; END $$;
CREATE TRIGGER mock_attempts_immutable BEFORE UPDATE OR DELETE ON mock_payment_attempts
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
CREATE TRIGGER mock_events_immutable BEFORE UPDATE OR DELETE ON mock_payment_events
    FOR EACH ROW EXECUTE FUNCTION reject_mock_evidence_mutation();
CREATE INDEX idx_mock_attempts_payment ON mock_payment_attempts(payment_id,created_at,attempt_id);
CREATE FUNCTION guard_mock_database() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE marked BOOLEAN := FALSE;
BEGIN
    IF NEW.method <> 'MOCK' THEN RETURN NEW; END IF;
    IF current_database() !~ '^football_booking_demo_[a-z0-9_]+$' OR current_user <> 'football_booking_demo'
        OR to_regclass('public.booking_demo_environment') IS NULL THEN
        RAISE EXCEPTION 'MOCK provenance requires dedicated DEMO database and role';
    END IF;
    EXECUTE 'SELECT count(*) = 1 AND min(environment) = ''DEMO'' FROM public.booking_demo_environment' INTO marked;
    IF NOT marked THEN RAISE EXCEPTION 'MOCK provenance requires DEMO marker'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER payments_mock_isolation BEFORE INSERT OR UPDATE ON payments
    FOR EACH ROW EXECUTE FUNCTION guard_mock_database();
CREATE TRIGGER refunds_mock_isolation BEFORE INSERT OR UPDATE ON refunds
    FOR EACH ROW EXECUTE FUNCTION guard_mock_database();
COMMENT ON TABLE mock_payment_events IS 'BD-02 observation evidence only. No signed merchant evidence or financial effect. BD-03 owns application.';
