-- S2-01 expand/migrate phase.
--
-- The legacy refund_* columns on payments are intentionally retained. They are
-- compatibility/audit evidence until every reader has moved to refunds and a
-- later, separately verified contract migration is approved.

ALTER TABLE payments
    ADD CONSTRAINT uk_payments_id_amount UNIQUE (id, amount);

CREATE TABLE refunds (
    id BIGSERIAL PRIMARY KEY,
    payment_id BIGINT NOT NULL,
    original_paid_amount NUMERIC(14, 2) NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    method VARCHAR(30) NOT NULL,
    provider VARCHAR(30),
    status VARCHAR(30) NOT NULL,
    attempt_reference VARCHAR(96) NOT NULL,
    provider_reference VARCHAR(128),
    provider_refund_id VARCHAR(128),
    evidence_reference VARCHAR(256),
    reason VARCHAR(1000),
    failure_reason VARCHAR(1000),
    review_reason VARCHAR(1000),
    acknowledged_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_refunds_payment_amount
        FOREIGN KEY (payment_id, original_paid_amount)
        REFERENCES payments (id, amount),
    CONSTRAINT ck_refunds_status CHECK (
        status IN ('REFUND_PENDING', 'REFUNDED', 'REFUND_FAILED', 'NEEDS_REVIEW')
    ),
    CONSTRAINT ck_refunds_amount_positive_whole_vnd CHECK (
        amount > 0 AND amount = trunc(amount)
    ),
    CONSTRAINT ck_refunds_original_paid_amount_whole_vnd CHECK (
        original_paid_amount > 0 AND original_paid_amount = trunc(original_paid_amount)
    ),
    CONSTRAINT ck_refunds_amount_not_above_original_paid CHECK (
        amount <= original_paid_amount
    ),
    CONSTRAINT ck_refunds_method CHECK (
        method IN ('CASH', 'BANK_TRANSFER', 'VNPAY', 'MOMO')
    ),
    CONSTRAINT ck_refunds_provider CHECK (
        provider IS NULL OR provider IN ('BANK_TRANSFER', 'VNPAY', 'MOMO')
    ),
    CONSTRAINT ck_refunds_method_provider CHECK (
        (method = 'CASH' AND provider IS NULL)
        OR (method <> 'CASH' AND provider = method)
    ),
    CONSTRAINT ck_refunds_provider_fields CHECK (
        provider IS NOT NULL
        OR (provider_reference IS NULL AND provider_refund_id IS NULL)
    ),
    CONSTRAINT ck_refunds_refunded_evidence CHECK (
        status <> 'REFUNDED'
        OR (
            acknowledged_at IS NOT NULL
            AND evidence_reference IS NOT NULL
            AND btrim(evidence_reference) <> ''
            AND (provider IS NULL OR (
                provider_reference IS NOT NULL
                AND btrim(provider_reference) <> ''
            ))
        )
    ),
    CONSTRAINT ck_refunds_acknowledgement_status CHECK (
        acknowledged_at IS NULL OR status = 'REFUNDED'
    ),
    CONSTRAINT ck_refunds_version_non_negative CHECK (version >= 0)
);

CREATE UNIQUE INDEX uk_refunds_attempt_reference
    ON refunds (attempt_reference);

CREATE UNIQUE INDEX uk_refunds_provider_reference
    ON refunds (provider, provider_reference)
    WHERE provider IS NOT NULL AND provider_reference IS NOT NULL;

CREATE UNIQUE INDEX uk_refunds_provider_refund_id
    ON refunds (provider, provider_refund_id)
    WHERE provider IS NOT NULL AND provider_refund_id IS NOT NULL;

CREATE INDEX idx_refunds_payment_created_at
    ON refunds (payment_id, created_at DESC, id DESC);

CREATE INDEX idx_refunds_payment_status
    ON refunds (payment_id, status);

-- V10's REFUNDED value only proves that this application wrote a local
-- refund marker. Its RF-* value was generated locally and is not provider
-- acknowledgement. Preserve the exact amount/reference/reason, but classify
-- the reconstructed refund as NEEDS_REVIEW rather than fabricating success.
INSERT INTO refunds (
    payment_id,
    original_paid_amount,
    amount,
    method,
    provider,
    status,
    attempt_reference,
    reason,
    review_reason,
    created_at,
    updated_at
)
SELECT
    payment.id,
    payment.amount,
    payment.amount,
    payment.method,
    payment.provider,
    'NEEDS_REVIEW',
    COALESCE(payment.refund_reference, 'LEGACY-REFUND-PAYMENT-' || payment.id),
    payment.refund_reason,
    'LEGACY_REFUNDED_WITHOUT_PROVIDER_ACKNOWLEDGEMENT',
    COALESCE(payment.refunded_at, payment.updated_at, payment.created_at),
    COALESCE(payment.updated_at, payment.refunded_at, payment.created_at)
FROM payments payment
WHERE payment.status = 'REFUNDED'
  AND payment.amount > 0
  AND payment.amount = trunc(payment.amount);

-- The V10 constraints describe the retired combined lifecycle and would reject
-- the deterministic conversion below. Drop them transactionally only after the
-- additive refund ledger and its legacy reconstruction are in place.
ALTER TABLE payments DROP CONSTRAINT ck_payments_status;
ALTER TABLE payments DROP CONSTRAINT ck_payments_timestamps;
DROP INDEX uk_payments_one_active_per_booking;

-- A legacy REFUNDED row has exact evidence that the charge was paid, but not
-- that a refund succeeded. Rows whose amount cannot form a valid VND refund
-- remain payment NEEDS_REVIEW with all legacy columns untouched.
UPDATE payments
SET status = CASE
        WHEN amount > 0 AND amount = trunc(amount) THEN 'PAID'
        ELSE 'NEEDS_REVIEW'
    END
WHERE status = 'REFUNDED';

-- Legacy CANCELLED encoded booking/payment coupling. DEC-002 does not permit
-- that state and does not authorize guessing FAILED or PENDING, so preserve it
-- fail-closed as NEEDS_REVIEW.
UPDATE payments
SET status = 'NEEDS_REVIEW'
WHERE status = 'CANCELLED';

ALTER TABLE payments
    ADD CONSTRAINT ck_payments_status CHECK (
        status IN ('UNPAID', 'PENDING', 'PAID', 'FAILED', 'NEEDS_REVIEW')
    ),
    ADD CONSTRAINT ck_payments_lifecycle_timestamps CHECK (
        (status IN ('UNPAID', 'PENDING', 'FAILED') AND paid_at IS NULL)
        OR (status = 'PAID' AND paid_at IS NOT NULL)
        OR status = 'NEEDS_REVIEW'
    ),
    ADD CONSTRAINT ck_payments_version_non_negative CHECK (version >= 0),
    ADD CONSTRAINT ck_payments_amount_whole_vnd CHECK (
        amount = trunc(amount)
    ) NOT VALID;

CREATE UNIQUE INDEX uk_payments_one_active_per_booking
    ON payments (booking_id)
    WHERE status IN ('UNPAID', 'PENDING');

COMMENT ON INDEX uk_payments_one_active_per_booking IS
    'Prevents concurrent open checkout obligations. PAID/NEEDS_REVIEW are excluded so legitimate legacy charge/refund history can coexist per booking.';

COMMENT ON TABLE refunds IS
    'Canonical S2-01 refund lifecycle. Absence of a row means no refund intent.';
COMMENT ON COLUMN refunds.attempt_reference IS
    'Stable refund intent/idempotency identity; not provider success evidence.';
COMMENT ON COLUMN refunds.evidence_reference IS
    'Auditable evidence required before REFUNDED; provider workflows are owned by S2-02A/S2-05.';
COMMENT ON COLUMN payments.refund_reference IS
    'Legacy compatibility evidence retained during expand/migrate; refunds is canonical.';
