CREATE TABLE stadium_operating_hours (
    id BIGSERIAL PRIMARY KEY,
    stadium_id BIGINT NOT NULL,
    day_of_week VARCHAR(9) NOT NULL,
    open_time TIME,
    close_time TIME,
    is_closed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_operating_hours_stadium FOREIGN KEY (stadium_id) REFERENCES stadiums (id),
    CONSTRAINT uk_operating_hours_stadium_day UNIQUE (stadium_id, day_of_week),
    CONSTRAINT ck_operating_hours_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                        'FRIDAY', 'SATURDAY', 'SUNDAY')
    ),
    CONSTRAINT ck_operating_hours_times CHECK (
        (is_closed = TRUE AND open_time IS NULL AND close_time IS NULL)
        OR
        (is_closed = FALSE AND open_time IS NOT NULL AND close_time IS NOT NULL
            AND open_time < close_time)
    )
);

CREATE INDEX idx_operating_hours_stadium_id
    ON stadium_operating_hours (stadium_id);

CREATE TABLE field_prices (
    id BIGSERIAL PRIMARY KEY,
    field_id BIGINT NOT NULL,
    day_of_week VARCHAR(9) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    price_per_hour NUMERIC(14, 2) NOT NULL,
    effective_from DATE NOT NULL,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_field_prices_field FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT ck_field_prices_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
                        'FRIDAY', 'SATURDAY', 'SUNDAY')
    ),
    CONSTRAINT ck_field_prices_times CHECK (start_time < end_time),
    CONSTRAINT ck_field_prices_amount CHECK (price_per_hour >= 0),
    CONSTRAINT ck_field_prices_effective_dates CHECK (
        effective_to IS NULL OR effective_from <= effective_to
    ),
    CONSTRAINT ck_field_prices_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_field_prices_field_day_status
    ON field_prices (field_id, day_of_week, status);
CREATE INDEX idx_field_prices_effective_dates
    ON field_prices (effective_from, effective_to);
