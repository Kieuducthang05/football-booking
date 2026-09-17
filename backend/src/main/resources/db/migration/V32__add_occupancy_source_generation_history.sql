-- S1-04 additive source-history expansion.
--
-- V29 deliberately kept one current occupancy reference on each booking or
-- override.  That shape cannot retain source attribution when replace/update
-- points the same aggregate at a new immutable occupancy row.  This table is
-- the minimal append-only history needed for multiple generations while the
-- existing domain columns remain the current-reference projection.

CREATE TABLE occupancy_source_generations (
    occupancy_id UUID PRIMARY KEY,
    source_id UUID NOT NULL,
    source_type VARCHAR(30) NOT NULL,
    generation_number BIGINT NOT NULL,
    booking_id BIGINT,
    field_slot_override_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_occupancy_source_generations_occupancy
        FOREIGN KEY (occupancy_id, source_id, source_type)
        REFERENCES field_slot_occupancies (id, source_id, source_type)
        MATCH FULL DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_occupancy_source_generations_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE RESTRICT,
    CONSTRAINT fk_occupancy_source_generations_override
        FOREIGN KEY (field_slot_override_id)
        REFERENCES field_slot_overrides (id) ON DELETE RESTRICT,
    CONSTRAINT ck_occupancy_source_generations_number
        CHECK (generation_number > 0),
    CONSTRAINT ck_occupancy_source_generations_owner CHECK (
        (booking_id IS NOT NULL AND field_slot_override_id IS NULL
            AND source_type IN ('ONLINE_BOOKING', 'OFFLINE_BOOKING', 'LEGACY_BOOKING'))
        OR
        (booking_id IS NULL AND field_slot_override_id IS NOT NULL
            AND source_type IN ('OWNER_BLOCK', 'CLOSURE'))
    ),
    CONSTRAINT uk_occupancy_source_generations_booking_generation
        UNIQUE (booking_id, generation_number),
    CONSTRAINT uk_occupancy_source_generations_override_generation
        UNIQUE (field_slot_override_id, generation_number)
);

CREATE INDEX idx_occupancy_source_generations_source
    ON occupancy_source_generations (source_id, generation_number);

CREATE FUNCTION prevent_occupancy_source_generation_rewrite()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'occupancy source generation history is immutable'
        USING ERRCODE = '23514',
              CONSTRAINT = 'ck_occupancy_source_generations_immutable';
END;
$$;

CREATE TRIGGER trg_occupancy_source_generations_immutable
BEFORE UPDATE OR DELETE ON occupancy_source_generations
FOR EACH ROW EXECUTE FUNCTION prevent_occupancy_source_generation_rewrite();

-- The current domain reference is a projection; the generation table is the
-- durable attribution for current and historical occupancies.  Only the
-- current generation is compared with mutable domain range/status fields.
CREATE OR REPLACE FUNCTION assert_field_slot_occupancy_consistency(checked_occupancy_id UUID)
RETURNS VOID
LANGUAGE plpgsql
AS $$
DECLARE
    occupancy_record field_slot_occupancies%ROWTYPE;
    generation_record occupancy_source_generations%ROWTYPE;
    booking_record RECORD;
    override_record RECORD;
    case_record RECORD;
    domain_is_active BOOLEAN;
    generation_is_current BOOLEAN;
    expected_start_at TIMESTAMPTZ;
    expected_end_at TIMESTAMPTZ;
    case_source_count BIGINT;
BEGIN
    SELECT * INTO occupancy_record
    FROM field_slot_occupancies
    WHERE id = checked_occupancy_id;

    IF NOT FOUND THEN
        RETURN;
    END IF;

    IF occupancy_record.source_type IN (
        'ONLINE_BOOKING', 'OFFLINE_BOOKING', 'LEGACY_BOOKING'
    ) THEN
        SELECT generation.* INTO generation_record
        FROM occupancy_source_generations generation
        WHERE generation.occupancy_id = occupancy_record.id
          AND generation.source_id = occupancy_record.source_id
          AND generation.source_type = occupancy_record.source_type
          AND generation.booking_id IS NOT NULL;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy booking generation is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        SELECT booking.*, template.slot_plan_id AS actual_slot_plan_id
        INTO booking_record
        FROM bookings booking
        LEFT JOIN field_slot_templates template ON template.id = booking.slot_template_id
        WHERE booking.id = generation_record.booking_id
          AND booking.occupancy_source_id = occupancy_record.source_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy booking source is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        generation_is_current := booking_record.occupancy_id = occupancy_record.id
            AND booking_record.occupancy_source_type = occupancy_record.source_type;

        IF generation_is_current THEN
            IF booking_record.field_id IS DISTINCT FROM occupancy_record.field_id
                    OR booking_record.booking_date IS DISTINCT FROM occupancy_record.booking_date
                    OR booking_record.start_at IS DISTINCT FROM occupancy_record.start_at
                    OR booking_record.end_at IS DISTINCT FROM occupancy_record.end_at
                    OR booking_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
                    OR booking_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
                RAISE EXCEPTION 'current occupancy booking identity or range does not match its source'
                    USING ERRCODE = '23514',
                          CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;

            IF (occupancy_record.source_type = 'ONLINE_BOOKING'
                    AND booking_record.status NOT IN (
                        'PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'EXPIRED', 'COMPLETED'
                    ))
                    OR (occupancy_record.source_type = 'OFFLINE_BOOKING'
                    AND booking_record.status NOT IN ('CONFIRMED', 'CANCELLED', 'COMPLETED')) THEN
                RAISE EXCEPTION 'occupancy booking status is invalid for its source type'
                    USING ERRCODE = '23514',
                          CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;

            domain_is_active := booking_record.status IN (
                'PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED'
            );
        ELSIF occupancy_record.released_at IS NULL THEN
            RAISE EXCEPTION 'non-current booking occupancy generation must be released'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_lifecycle_consistency';
        END IF;
    ELSIF occupancy_record.source_type IN ('OWNER_BLOCK', 'CLOSURE') THEN
        SELECT generation.* INTO generation_record
        FROM occupancy_source_generations generation
        WHERE generation.occupancy_id = occupancy_record.id
          AND generation.source_id = occupancy_record.source_id
          AND generation.source_type = occupancy_record.source_type
          AND generation.field_slot_override_id IS NOT NULL;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy override generation is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        SELECT override_row.*, template.slot_plan_id AS actual_slot_plan_id,
               template.start_time AS template_start_time,
               template.end_time AS template_end_time
        INTO override_record
        FROM field_slot_overrides override_row
        LEFT JOIN field_slot_templates template
            ON template.id = override_row.slot_template_id
        WHERE override_row.id = generation_record.field_slot_override_id
          AND override_row.occupancy_source_id = occupancy_record.source_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy override source is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        generation_is_current := override_record.occupancy_id = occupancy_record.id
            AND override_record.occupancy_source_type = occupancy_record.source_type;

        IF generation_is_current THEN
            IF override_record.field_id IS DISTINCT FROM occupancy_record.field_id
                    OR override_record.specific_date IS DISTINCT FROM occupancy_record.booking_date
                    OR override_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
                    OR override_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
                RAISE EXCEPTION 'current occupancy override identity does not match its source'
                    USING ERRCODE = '23514',
                          CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;

            IF override_record.override_scope = 'SLOT' THEN
                expected_start_at := (override_record.specific_date
                    + override_record.template_start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh';
                expected_end_at := (override_record.specific_date
                    + override_record.template_end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh';
            ELSE
                expected_start_at := override_record.specific_date::timestamp
                    AT TIME ZONE 'Asia/Ho_Chi_Minh';
                expected_end_at := (override_record.specific_date + 1)::timestamp
                    AT TIME ZONE 'Asia/Ho_Chi_Minh';
            END IF;

            IF occupancy_record.start_at IS DISTINCT FROM expected_start_at
                    OR occupancy_record.end_at IS DISTINCT FROM expected_end_at THEN
                RAISE EXCEPTION 'current occupancy override range does not match its source'
                    USING ERRCODE = '23514',
                          CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;

            IF occupancy_record.source_type = 'OWNER_BLOCK' THEN
                IF override_record.override_scope <> 'SLOT'
                        OR override_record.availability_status NOT IN (
                            'AVAILABLE', 'BLOCKED', 'MAINTENANCE'
                        ) THEN
                    RAISE EXCEPTION 'occupancy owner-block source is invalid'
                        USING ERRCODE = '23514',
                              CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
                END IF;
                domain_is_active := override_record.availability_status IN (
                    'BLOCKED', 'MAINTENANCE'
                );
            ELSE
                IF override_record.availability_status NOT IN ('AVAILABLE', 'CLOSED') THEN
                    RAISE EXCEPTION 'occupancy closure source is invalid'
                        USING ERRCODE = '23514',
                              CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
                END IF;
                domain_is_active := override_record.availability_status = 'CLOSED';
            END IF;
        ELSIF occupancy_record.released_at IS NULL THEN
            RAISE EXCEPTION 'non-current override occupancy generation must be released'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_lifecycle_consistency';
        END IF;
    ELSE
        SELECT * INTO case_record
        FROM legacy_occupancy_cases legacy_case
        WHERE legacy_case.occupancy_id = occupancy_record.id
          AND legacy_case.id = occupancy_record.source_id
          AND legacy_case.source_type = occupancy_record.source_type;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy quarantine source is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        IF case_record.field_id IS DISTINCT FROM occupancy_record.field_id
                OR case_record.booking_date IS DISTINCT FROM occupancy_record.booking_date THEN
            RAISE EXCEPTION 'occupancy quarantine scope does not match its source'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        SELECT (SELECT count(*) FROM legacy_occupancy_case_bookings booking_mapping
                    WHERE booking_mapping.case_id = case_record.id)
             + (SELECT count(*) FROM legacy_occupancy_case_overrides override_mapping
                    WHERE override_mapping.case_id = case_record.id)
        INTO case_source_count;

        IF case_source_count = 0 THEN
            RAISE EXCEPTION 'occupancy quarantine requires at least one durable source mapping'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        domain_is_active := case_record.status = 'OPEN';
        generation_is_current := TRUE;
    END IF;

    IF generation_is_current
            AND domain_is_active IS DISTINCT FROM (occupancy_record.released_at IS NULL) THEN
        RAISE EXCEPTION 'occupancy lifecycle does not match active state of its source'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_field_slot_occupancies_lifecycle_consistency';
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION validate_field_slot_occupancy_consistency()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    old_occupancy_id UUID;
    new_occupancy_id UUID;
BEGIN
    IF TG_TABLE_NAME = 'field_slot_occupancies' THEN
        old_occupancy_id := CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN OLD.id END;
        new_occupancy_id := CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN NEW.id END;
    ELSIF TG_TABLE_NAME IN ('bookings', 'field_slot_overrides', 'legacy_occupancy_cases') THEN
        old_occupancy_id := CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN OLD.occupancy_id END;
        new_occupancy_id := CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN NEW.occupancy_id END;
    ELSIF TG_TABLE_NAME = 'occupancy_source_generations' THEN
        old_occupancy_id := CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN OLD.occupancy_id END;
        new_occupancy_id := CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN NEW.occupancy_id END;
    ELSE
        IF TG_OP IN ('UPDATE', 'DELETE') THEN
            SELECT occupancy_id INTO old_occupancy_id
            FROM legacy_occupancy_cases WHERE id = OLD.case_id;
        END IF;
        IF TG_OP IN ('INSERT', 'UPDATE') THEN
            SELECT occupancy_id INTO new_occupancy_id
            FROM legacy_occupancy_cases WHERE id = NEW.case_id;
        END IF;
    END IF;

    IF old_occupancy_id IS NOT NULL THEN
        PERFORM assert_field_slot_occupancy_consistency(old_occupancy_id);
    END IF;
    IF new_occupancy_id IS NOT NULL
            AND new_occupancy_id IS DISTINCT FROM old_occupancy_id THEN
        PERFORM assert_field_slot_occupancy_consistency(new_occupancy_id);
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_occupancy_source_generations_consistent
AFTER INSERT OR UPDATE OR DELETE ON occupancy_source_generations
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

-- Upgrade-safe backfill: existing single current links become generation 1.
-- No occupancy or domain identity/range/lifecycle column is rewritten.
INSERT INTO occupancy_source_generations (
    occupancy_id, source_id, source_type, generation_number, booking_id, created_at)
SELECT booking.occupancy_id, booking.occupancy_source_id,
       booking.occupancy_source_type, 1, booking.id, occupancy.created_at
FROM bookings booking
JOIN field_slot_occupancies occupancy ON occupancy.id = booking.occupancy_id
WHERE booking.occupancy_id IS NOT NULL
ON CONFLICT (occupancy_id) DO NOTHING;

INSERT INTO occupancy_source_generations (
    occupancy_id, source_id, source_type, generation_number,
    field_slot_override_id, created_at)
SELECT override_row.occupancy_id, override_row.occupancy_source_id,
       override_row.occupancy_source_type, 1, override_row.id, occupancy.created_at
FROM field_slot_overrides override_row
JOIN field_slot_occupancies occupancy ON occupancy.id = override_row.occupancy_id
WHERE override_row.occupancy_id IS NOT NULL
ON CONFLICT (occupancy_id) DO NOTHING;
