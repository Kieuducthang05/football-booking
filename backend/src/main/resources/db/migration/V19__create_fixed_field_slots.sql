CREATE TABLE field_slot_plans (
    id BIGSERIAL PRIMARY KEY,
    field_id BIGINT NOT NULL,
    source_plan_id BIGINT,
    name VARCHAR(150) NOT NULL,
    duration_minutes INTEGER NOT NULL,
    break_minutes INTEGER NOT NULL,
    window_start_time TIME NOT NULL,
    window_end_time TIME NOT NULL,
    effective_from DATE NOT NULL,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_field_slot_plans_field
        FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT fk_field_slot_plans_source
        FOREIGN KEY (source_plan_id) REFERENCES field_slot_plans (id),
    CONSTRAINT ck_field_slot_plans_name CHECK (BTRIM(name) <> ''),
    CONSTRAINT ck_field_slot_plans_duration CHECK (
        duration_minutes BETWEEN 30 AND 240
        AND MOD(duration_minutes, 15) = 0
    ),
    CONSTRAINT ck_field_slot_plans_break CHECK (
        break_minutes BETWEEN 0 AND 60
        AND MOD(break_minutes, 5) = 0
    ),
    CONSTRAINT ck_field_slot_plans_window CHECK (
        window_start_time < window_end_time
    ),
    CONSTRAINT ck_field_slot_plans_effective_dates CHECK (
        effective_to IS NULL OR effective_from <= effective_to
    ),
    CONSTRAINT ck_field_slot_plans_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'INACTIVE')
    )
);

CREATE INDEX idx_field_slot_plans_field_status_dates
    ON field_slot_plans (field_id, status, effective_from, effective_to);

CREATE TABLE field_slot_plan_days (
    id BIGSERIAL PRIMARY KEY,
    slot_plan_id BIGINT NOT NULL,
    day_of_week VARCHAR(9) NOT NULL,
    CONSTRAINT fk_field_slot_plan_days_plan
        FOREIGN KEY (slot_plan_id) REFERENCES field_slot_plans (id) ON DELETE CASCADE,
    CONSTRAINT uk_field_slot_plan_days_plan_day UNIQUE (slot_plan_id, day_of_week),
    CONSTRAINT ck_field_slot_plan_days_day CHECK (
        day_of_week IN (
            'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY',
            'FRIDAY', 'SATURDAY', 'SUNDAY'
        )
    )
);

CREATE INDEX idx_field_slot_plan_days_day_plan
    ON field_slot_plan_days (day_of_week, slot_plan_id);

CREATE TABLE field_slot_templates (
    id BIGSERIAL PRIMARY KEY,
    slot_plan_id BIGINT NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    price_amount NUMERIC(14, 2) NOT NULL,
    is_bookable BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_field_slot_templates_plan
        FOREIGN KEY (slot_plan_id) REFERENCES field_slot_plans (id) ON DELETE CASCADE,
    CONSTRAINT uk_field_slot_templates_plan_time
        UNIQUE (slot_plan_id, start_time, end_time),
    CONSTRAINT ck_field_slot_templates_times CHECK (start_time < end_time),
    CONSTRAINT ck_field_slot_templates_price CHECK (price_amount > 0),
    CONSTRAINT ck_field_slot_templates_display_order CHECK (display_order >= 0)
);

CREATE INDEX idx_field_slot_templates_plan_order
    ON field_slot_templates (slot_plan_id, display_order);

CREATE TABLE field_slot_overrides (
    id BIGSERIAL PRIMARY KEY,
    field_id BIGINT NOT NULL,
    specific_date DATE NOT NULL,
    override_scope VARCHAR(20) NOT NULL,
    slot_template_id BIGINT,
    availability_status VARCHAR(20) NOT NULL,
    override_price NUMERIC(14, 2),
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_field_slot_overrides_field
        FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT fk_field_slot_overrides_template
        FOREIGN KEY (slot_template_id) REFERENCES field_slot_templates (id) ON DELETE CASCADE,
    CONSTRAINT ck_field_slot_overrides_scope CHECK (
        override_scope IN ('SLOT', 'FULL_DAY')
    ),
    CONSTRAINT ck_field_slot_overrides_template_scope CHECK (
        (override_scope = 'FULL_DAY' AND slot_template_id IS NULL)
        OR (override_scope = 'SLOT' AND slot_template_id IS NOT NULL)
    ),
    CONSTRAINT ck_field_slot_overrides_status CHECK (
        availability_status IN ('AVAILABLE', 'BLOCKED', 'MAINTENANCE', 'CLOSED')
    ),
    CONSTRAINT ck_field_slot_overrides_price CHECK (
        override_price IS NULL OR override_price > 0
    ),
    CONSTRAINT ck_field_slot_overrides_reason CHECK (
        reason IS NULL OR BTRIM(reason) <> ''
    )
);

CREATE UNIQUE INDEX ux_field_slot_overrides_full_day
    ON field_slot_overrides (field_id, specific_date)
    WHERE override_scope = 'FULL_DAY';

CREATE UNIQUE INDEX ux_field_slot_overrides_slot
    ON field_slot_overrides (field_id, specific_date, slot_template_id)
    WHERE override_scope = 'SLOT';

CREATE INDEX idx_field_slot_overrides_field_date
    ON field_slot_overrides (field_id, specific_date);

ALTER TABLE bookings
    ADD COLUMN pricing_mode VARCHAR(20) NOT NULL DEFAULT 'HOURLY_LEGACY',
    ADD COLUMN slot_template_id BIGINT,
    ADD COLUMN slot_duration_minutes INTEGER,
    ADD COLUMN fixed_slot_price NUMERIC(14, 2),
    ADD CONSTRAINT fk_bookings_slot_template
        FOREIGN KEY (slot_template_id) REFERENCES field_slot_templates (id),
    ADD CONSTRAINT ck_bookings_pricing_mode CHECK (
        pricing_mode IN ('HOURLY_LEGACY', 'FIXED_SLOT')
    ),
    ADD CONSTRAINT ck_bookings_slot_duration CHECK (
        slot_duration_minutes IS NULL OR slot_duration_minutes > 0
    ),
    ADD CONSTRAINT ck_bookings_fixed_slot_price CHECK (
        fixed_slot_price IS NULL OR fixed_slot_price > 0
    ),
    ADD CONSTRAINT ck_bookings_fixed_slot_snapshot CHECK (
        (pricing_mode = 'HOURLY_LEGACY'
            AND slot_template_id IS NULL
            AND slot_duration_minutes IS NULL
            AND fixed_slot_price IS NULL)
        OR
        (pricing_mode = 'FIXED_SLOT'
            AND slot_template_id IS NOT NULL
            AND slot_duration_minutes IS NOT NULL
            AND fixed_slot_price IS NOT NULL)
    );

CREATE UNIQUE INDEX ux_bookings_active_fixed_slot
    ON bookings (field_id, booking_date, slot_template_id)
    WHERE slot_template_id IS NOT NULL
      AND status IN ('PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED');
