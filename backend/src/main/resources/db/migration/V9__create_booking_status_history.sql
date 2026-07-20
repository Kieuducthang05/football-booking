CREATE TABLE booking_status_history (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    old_status VARCHAR(30) NOT NULL,
    new_status VARCHAR(30) NOT NULL,
    changed_by BIGINT NOT NULL,
    reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_booking_status_history_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_status_history_changed_by
        FOREIGN KEY (changed_by) REFERENCES users (id),
    CONSTRAINT ck_booking_status_history_old_status CHECK (
        old_status IN (
            'PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED', 'COMPLETED',
            'CANCELLED', 'REJECTED', 'EXPIRED'
        )
    ),
    CONSTRAINT ck_booking_status_history_new_status CHECK (
        new_status IN (
            'PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED', 'COMPLETED',
            'CANCELLED', 'REJECTED', 'EXPIRED'
        )
    ),
    CONSTRAINT ck_booking_status_history_changed CHECK (old_status <> new_status),
    CONSTRAINT ck_booking_status_history_reason CHECK (
        reason IS NULL OR BTRIM(reason) <> ''
    )
);

CREATE INDEX idx_booking_status_history_booking_created_at
    ON booking_status_history (booking_id, created_at, id);

