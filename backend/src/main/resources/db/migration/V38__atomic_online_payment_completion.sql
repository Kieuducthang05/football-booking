-- No historical event is declared applied by this upgrade.
ALTER TABLE payment_provider_events
    ADD COLUMN applied_event_id UUID REFERENCES payment_provider_events(event_id),
    ADD COLUMN effect_completed_at TIMESTAMPTZ,
    ADD COLUMN last_effect_attempt_at TIMESTAMPTZ,
    ADD COLUMN effect_failure_code VARCHAR(80);

ALTER TABLE payment_provider_events DROP CONSTRAINT ck_payment_provider_events_effect;
ALTER TABLE payment_provider_events ADD CONSTRAINT ck_payment_provider_events_effect CHECK (
    effect_status IN ('PENDING_S2_03', 'NOT_APPLICABLE', 'APPLIED', 'ALREADY_APPLIED')
);
ALTER TABLE payment_provider_events ADD CONSTRAINT ck_provider_effect_completion CHECK (
    (effect_status IN ('APPLIED', 'ALREADY_APPLIED')
        AND verification_status = 'VERIFIED' AND signature_verified
        AND normalized_result = 'SUCCESS' AND applied_event_id IS NOT NULL
        AND effect_completed_at IS NOT NULL
        AND (effect_status <> 'APPLIED' OR applied_event_id = event_id))
    OR (effect_status IN ('PENDING_S2_03', 'NOT_APPLICABLE')
        AND applied_event_id IS NULL AND effect_completed_at IS NULL)
);

CREATE TABLE online_payment_completions (
    payment_id BIGINT PRIMARY KEY REFERENCES payments(id),
    booking_id BIGINT NOT NULL UNIQUE REFERENCES bookings(id),
    applied_event_id UUID NOT NULL UNIQUE REFERENCES payment_provider_events(event_id),
    provider VARCHAR(30) NOT NULL CHECK (provider = 'VNPAY'),
    merchant_account_fingerprint VARCHAR(64) NOT NULL,
    provider_transaction_id VARCHAR(128) NOT NULL CHECK (length(trim(provider_transaction_id)) > 0),
    completed_at TIMESTAMPTZ NOT NULL,
    UNIQUE (provider, merchant_account_fingerprint, provider_transaction_id)
);

ALTER TABLE payments ADD CONSTRAINT uk_payments_id_booking UNIQUE (id, booking_id);
ALTER TABLE online_payment_completions ADD CONSTRAINT fk_online_completion_payment_booking
    FOREIGN KEY (payment_id, booking_id) REFERENCES payments(id, booking_id);
ALTER TABLE online_payment_completions ADD CONSTRAINT uk_online_completion_event_payment
    UNIQUE (applied_event_id, payment_id);
ALTER TABLE payment_provider_events ADD CONSTRAINT fk_provider_effect_completion
    FOREIGN KEY (applied_event_id, payment_id)
    REFERENCES online_payment_completions(applied_event_id, payment_id)
    DEFERRABLE INITIALLY DEFERRED;

CREATE FUNCTION protect_provider_event_observation() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(NEW) - ARRAY['effect_status','applied_event_id','effect_completed_at',
            'last_effect_attempt_at','effect_failure_code','last_received_at','receipt_count'])
        IS DISTINCT FROM
       (to_jsonb(OLD) - ARRAY['effect_status','applied_event_id','effect_completed_at',
            'last_effect_attempt_at','effect_failure_code','last_received_at','receipt_count']) THEN
        RAISE EXCEPTION 'provider observation is immutable' USING ERRCODE = '23514';
    END IF;
    IF OLD.effect_status IN ('APPLIED','ALREADY_APPLIED') AND
       (NEW.effect_status, NEW.applied_event_id, NEW.effect_completed_at)
       IS DISTINCT FROM (OLD.effect_status, OLD.applied_event_id, OLD.effect_completed_at) THEN
        RAISE EXCEPTION 'completed provider effect is immutable' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END; $$;
CREATE TRIGGER trg_provider_event_observation_immutable BEFORE UPDATE ON payment_provider_events
FOR EACH ROW EXECUTE FUNCTION protect_provider_event_observation();

CREATE TRIGGER trg_online_payment_completion_immutable BEFORE UPDATE ON online_payment_completions
FOR EACH ROW EXECUTE FUNCTION reject_payment_attempt_update();

COMMENT ON TABLE online_payment_completions IS
    'S2-03 technical normal-flow completion identity. Inserted atomically with payment, booking, history and event finalization; no financial recovery policy.';
