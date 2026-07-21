CREATE TABLE payments (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    method VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    provider VARCHAR(30),
    payment_reference VARCHAR(64) NOT NULL,
    provider_transaction_id VARCHAR(128),
    refund_reference VARCHAR(64),
    paid_at TIMESTAMPTZ,
    refunded_at TIMESTAMPTZ,
    failed_reason VARCHAR(1000),
    refund_reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_payments_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE CASCADE,
    CONSTRAINT uk_payments_payment_reference UNIQUE (payment_reference),
    CONSTRAINT ck_payments_amount CHECK (amount >= 0),
    CONSTRAINT ck_payments_method CHECK (
        method IN ('CASH', 'BANK_TRANSFER', 'VNPAY', 'MOMO')
    ),
    CONSTRAINT ck_payments_status CHECK (
        status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED', 'REFUNDED')
    ),
    CONSTRAINT ck_payments_provider CHECK (
        provider IS NULL OR provider IN ('BANK_TRANSFER', 'VNPAY', 'MOMO')
    ),
    CONSTRAINT ck_payments_method_provider CHECK (
        (method = 'CASH' AND provider IS NULL)
        OR (method <> 'CASH' AND provider = method)
    ),
    CONSTRAINT ck_payments_timestamps CHECK (
        (status = 'PENDING' AND paid_at IS NULL AND refunded_at IS NULL)
        OR (status IN ('FAILED', 'CANCELLED') AND paid_at IS NULL AND refunded_at IS NULL)
        OR (status = 'PAID' AND paid_at IS NOT NULL AND refunded_at IS NULL)
        OR (status = 'REFUNDED' AND paid_at IS NOT NULL AND refunded_at IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uk_payments_provider_transaction
    ON payments (provider, provider_transaction_id)
    WHERE provider IS NOT NULL AND provider_transaction_id IS NOT NULL;

CREATE UNIQUE INDEX uk_payments_refund_reference
    ON payments (refund_reference)
    WHERE refund_reference IS NOT NULL;

CREATE UNIQUE INDEX uk_payments_one_active_per_booking
    ON payments (booking_id)
    WHERE status IN ('PENDING', 'PAID');

CREATE INDEX idx_payments_booking_created_at
    ON payments (booking_id, created_at DESC, id DESC);
