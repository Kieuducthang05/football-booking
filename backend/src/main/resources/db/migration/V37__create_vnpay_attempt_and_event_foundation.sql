CREATE TABLE payment_attempts (
    id BIGSERIAL PRIMARY KEY,
    attempt_id UUID NOT NULL,
    payment_id BIGINT NOT NULL,
    provider VARCHAR(30) NOT NULL,
    merchant_transaction_reference VARCHAR(100) NOT NULL,
    merchant_account_fingerprint VARCHAR(64) NOT NULL,
    expected_amount NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    request_ip_address VARCHAR(45) NOT NULL,
    request_created_at TIMESTAMPTZ NOT NULL,
    request_expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_payment_attempts_payment
        FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE RESTRICT,
    CONSTRAINT uk_payment_attempts_attempt_id UNIQUE (attempt_id),
    CONSTRAINT uk_payment_attempts_provider_txn_ref
        UNIQUE (provider, merchant_transaction_reference),
    CONSTRAINT ck_payment_attempts_provider CHECK (provider = 'VNPAY'),
    CONSTRAINT ck_payment_attempts_amount_whole_vnd CHECK (
        expected_amount > 0 AND expected_amount = trunc(expected_amount)
    ),
    CONSTRAINT ck_payment_attempts_currency CHECK (currency = 'VND'),
    CONSTRAINT ck_payment_attempts_time CHECK (request_expires_at > request_created_at)
);

CREATE INDEX idx_payment_attempts_payment_created
    ON payment_attempts (payment_id, created_at DESC, id DESC);

CREATE FUNCTION reject_payment_attempt_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'payment attempts are immutable'
        USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_payment_attempts_immutable
BEFORE UPDATE ON payment_attempts
FOR EACH ROW
EXECUTE FUNCTION reject_payment_attempt_update();

CREATE TABLE payment_provider_events (
    event_id UUID PRIMARY KEY,
    provider VARCHAR(30) NOT NULL,
    event_fingerprint VARCHAR(64) NOT NULL,
    attempt_id BIGINT,
    payment_id BIGINT,
    merchant_account_fingerprint VARCHAR(64),
    merchant_transaction_reference VARCHAR(100),
    provider_transaction_id VARCHAR(128),
    provider_pay_date VARCHAR(14),
    amount NUMERIC(14, 2),
    currency VARCHAR(3),
    response_code VARCHAR(20),
    transaction_status VARCHAR(20),
    signature_verified BOOLEAN NOT NULL,
    verification_status VARCHAR(20) NOT NULL,
    normalized_result VARCHAR(20) NOT NULL,
    rejection_reason VARCHAR(80),
    effect_status VARCHAR(30) NOT NULL,
    canonical_payload_hash VARCHAR(64) NOT NULL,
    first_received_at TIMESTAMPTZ NOT NULL,
    last_received_at TIMESTAMPTZ NOT NULL,
    receipt_count INTEGER NOT NULL DEFAULT 1,
    CONSTRAINT fk_payment_provider_events_attempt
        FOREIGN KEY (attempt_id) REFERENCES payment_attempts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payment_provider_events_payment
        FOREIGN KEY (payment_id) REFERENCES payments (id) ON DELETE RESTRICT,
    CONSTRAINT uk_payment_provider_events_fingerprint
        UNIQUE (provider, event_fingerprint),
    CONSTRAINT ck_payment_provider_events_provider CHECK (provider = 'VNPAY'),
    CONSTRAINT ck_payment_provider_events_verification CHECK (
        verification_status IN ('VERIFIED', 'REJECTED')
    ),
    CONSTRAINT ck_payment_provider_events_result CHECK (
        normalized_result IN ('SUCCESS', 'NON_SUCCESS', 'UNKNOWN')
    ),
    CONSTRAINT ck_payment_provider_events_effect CHECK (
        effect_status IN ('PENDING_S2_03', 'NOT_APPLICABLE')
    ),
    CONSTRAINT ck_payment_provider_events_receipts CHECK (receipt_count > 0),
    CONSTRAINT ck_payment_provider_events_time CHECK (last_received_at >= first_received_at),
    CONSTRAINT ck_payment_provider_events_verified_shape CHECK (
        verification_status <> 'VERIFIED'
        OR (
            signature_verified
            AND attempt_id IS NOT NULL
            AND payment_id IS NOT NULL
            AND rejection_reason IS NULL
        )
    ),
    CONSTRAINT ck_payment_provider_events_pending_effect CHECK (
        effect_status <> 'PENDING_S2_03'
        OR (verification_status = 'VERIFIED' AND normalized_result = 'SUCCESS')
    )
);

CREATE INDEX idx_payment_provider_events_attempt_received
    ON payment_provider_events (attempt_id, first_received_at, event_id);
CREATE INDEX idx_payment_provider_events_pending_effect
    ON payment_provider_events (first_received_at, event_id)
    WHERE effect_status = 'PENDING_S2_03';

CREATE TABLE payment_provider_event_raw_evidence (
    event_id UUID PRIMARY KEY,
    redacted_payload TEXT NOT NULL,
    payload_sha256 VARCHAR(64) NOT NULL,
    retained_at TIMESTAMPTZ NOT NULL,
    purge_after TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_payment_provider_event_raw_event
        FOREIGN KEY (event_id) REFERENCES payment_provider_events (event_id) ON DELETE CASCADE,
    CONSTRAINT ck_payment_provider_event_raw_time CHECK (purge_after > retained_at),
    CONSTRAINT ck_payment_provider_event_raw_bounded CHECK (
        octet_length(redacted_payload) <= 32768
    )
);

CREATE INDEX idx_payment_provider_event_raw_purge
    ON payment_provider_event_raw_evidence (purge_after);

COMMENT ON TABLE payment_attempts IS
    'Immutable checkout attempt. A payment may have multiple attempts; each VNPay TxnRef belongs to exactly one attempt and all updates are rejected.';
COMMENT ON TABLE payment_provider_events IS
    'Durable normalized VNPay observations. Exact duplicate identity is provider plus SHA-256 of the canonical signed payload.';
COMMENT ON COLUMN payment_provider_events.effect_status IS
    'Technical downstream state only; it is not Payment.status. S2-03 owns PENDING_S2_03 effects.';
COMMENT ON TABLE payment_provider_event_raw_evidence IS
    'Redacted raw IPN evidence retained for 180 days; normalized payment_provider_events rows are retained with payment history.';
