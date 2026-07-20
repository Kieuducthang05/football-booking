CREATE TABLE bookings (
    id BIGSERIAL PRIMARY KEY,
    booking_code VARCHAR(30) NOT NULL,
    customer_id BIGINT NOT NULL,
    field_id BIGINT NOT NULL,
    booking_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    unit_price NUMERIC(14, 2) NOT NULL,
    total_price NUMERIC(14, 2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    contact_name VARCHAR(100) NOT NULL,
    contact_phone VARCHAR(20) NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_bookings_booking_code UNIQUE (booking_code),
    CONSTRAINT fk_bookings_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_bookings_field FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT ck_bookings_time_range CHECK (start_time < end_time),
    CONSTRAINT ck_bookings_prices CHECK (unit_price >= 0 AND total_price >= 0),
    CONSTRAINT ck_bookings_contact_name CHECK (BTRIM(contact_name) <> ''),
    CONSTRAINT ck_bookings_contact_phone CHECK (contact_phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_bookings_status CHECK (
        status IN (
            'PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED', 'COMPLETED',
            'CANCELLED', 'REJECTED', 'EXPIRED'
        )
    )
);

CREATE INDEX idx_bookings_field_date ON bookings (field_id, booking_date);
CREATE INDEX idx_bookings_customer_created_at ON bookings (customer_id, created_at DESC);
CREATE INDEX idx_bookings_field_date_status_time
    ON bookings (field_id, booking_date, status, start_time, end_time);
