-- S1-01 expand phase. This migration creates the canonical occupancy ledger
-- and source-reference foundation without backfilling legacy rows or enabling
-- the active exact-slot/GiST conflict constraints owned by S1-02/S1-03.

ALTER TABLE field_slot_plans
    ADD CONSTRAINT uk_field_slot_plans_id_field UNIQUE (id, field_id);

ALTER TABLE field_slot_templates
    ADD CONSTRAINT uk_field_slot_templates_id_plan UNIQUE (id, slot_plan_id);

CREATE TABLE field_occupancy_days (
    field_id BIGINT NOT NULL,
    booking_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (field_id, booking_date),
    CONSTRAINT fk_field_occupancy_days_field
        FOREIGN KEY (field_id) REFERENCES fields (id) ON DELETE RESTRICT
);

CREATE TABLE field_slot_occupancies (
    id UUID PRIMARY KEY,
    field_id BIGINT NOT NULL,
    booking_date DATE NOT NULL,
    slot_plan_id BIGINT,
    slot_template_id BIGINT,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ NOT NULL,
    occupied_during TSTZRANGE GENERATED ALWAYS AS (
        tstzrange(start_at, end_at, '[)')
    ) STORED,
    source_type VARCHAR(30) NOT NULL,
    source_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    created_actor_type VARCHAR(20) NOT NULL,
    created_by BIGINT,
    correlation_id UUID NOT NULL,
    released_at TIMESTAMPTZ,
    released_actor_type VARCHAR(20),
    released_by BIGINT,
    release_reason VARCHAR(500),
    release_correlation_id UUID,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_field_slot_occupancies_day
        FOREIGN KEY (field_id, booking_date)
        REFERENCES field_occupancy_days (field_id, booking_date)
        ON DELETE RESTRICT,
    CONSTRAINT fk_field_slot_occupancies_plan_field
        FOREIGN KEY (slot_plan_id, field_id)
        REFERENCES field_slot_plans (id, field_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_field_slot_occupancies_template_plan
        FOREIGN KEY (slot_template_id, slot_plan_id)
        REFERENCES field_slot_templates (id, slot_plan_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_field_slot_occupancies_created_by
        FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_field_slot_occupancies_released_by
        FOREIGN KEY (released_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_field_slot_occupancies_range CHECK (start_at < end_at),
    CONSTRAINT ck_field_slot_occupancies_booking_date CHECK (
        booking_date = (start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date
    ),
    CONSTRAINT ck_field_slot_occupancies_source_type CHECK (
        source_type IN (
            'ONLINE_BOOKING', 'OFFLINE_BOOKING', 'OWNER_BLOCK', 'CLOSURE',
            'LEGACY_BOOKING', 'LEGACY_QUARANTINE'
        )
    ),
    CONSTRAINT ck_field_slot_occupancies_slot_reference CHECK (
        (slot_plan_id IS NULL AND slot_template_id IS NULL)
        OR (slot_plan_id IS NOT NULL AND slot_template_id IS NOT NULL)
    ),
    CONSTRAINT ck_field_slot_occupancies_source_slot_shape CHECK (
        (source_type IN ('ONLINE_BOOKING', 'OFFLINE_BOOKING', 'OWNER_BLOCK')
            AND slot_plan_id IS NOT NULL)
        OR source_type = 'CLOSURE'
        OR source_type = 'LEGACY_BOOKING'
        OR (source_type = 'LEGACY_QUARANTINE' AND slot_plan_id IS NULL)
    ),
    CONSTRAINT ck_field_slot_occupancies_created_actor CHECK (
        created_actor_type IN ('USER', 'SYSTEM', 'MIGRATION')
        AND ((created_actor_type = 'USER' AND created_by IS NOT NULL)
            OR (created_actor_type <> 'USER' AND created_by IS NULL))
    ),
    CONSTRAINT ck_field_slot_occupancies_release_shape CHECK (
        (released_at IS NULL
            AND released_actor_type IS NULL
            AND released_by IS NULL
            AND release_reason IS NULL
            AND release_correlation_id IS NULL)
        OR
        (released_at IS NOT NULL
            AND released_at >= created_at
            AND released_actor_type IN ('USER', 'SYSTEM', 'MIGRATION')
            AND ((released_actor_type = 'USER' AND released_by IS NOT NULL)
                OR (released_actor_type <> 'USER' AND released_by IS NULL))
            AND BTRIM(release_reason) <> ''
            AND release_correlation_id IS NOT NULL)
    ),
    CONSTRAINT ck_field_slot_occupancies_version CHECK (version >= 0),
    CONSTRAINT uk_field_slot_occupancies_source_reference
        UNIQUE (id, source_id, source_type),
    CONSTRAINT ux_field_slot_occupancies_source_lifecycle
        UNIQUE (source_type, source_id, correlation_id)
);

CREATE INDEX idx_field_slot_occupancies_field_date_active
    ON field_slot_occupancies (field_id, booking_date, start_at, end_at)
    WHERE released_at IS NULL;

CREATE INDEX idx_field_slot_occupancies_source
    ON field_slot_occupancies (source_type, source_id);

ALTER TABLE bookings
    ADD COLUMN occupancy_id UUID,
    ADD COLUMN occupancy_source_id UUID,
    ADD COLUMN occupancy_source_type VARCHAR(30),
    ADD CONSTRAINT ck_bookings_occupancy_source_type CHECK (
        occupancy_source_type IS NULL
        OR occupancy_source_type IN (
            'ONLINE_BOOKING', 'OFFLINE_BOOKING', 'LEGACY_BOOKING'
        )
    ),
    ADD CONSTRAINT uk_bookings_occupancy_id UNIQUE (occupancy_id),
    ADD CONSTRAINT uk_bookings_occupancy_source_identity
        UNIQUE (occupancy_source_id, occupancy_source_type),
    ADD CONSTRAINT fk_bookings_occupancy_source
        FOREIGN KEY (occupancy_id, occupancy_source_id, occupancy_source_type)
        REFERENCES field_slot_occupancies (id, source_id, source_type)
        MATCH FULL
        DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE field_slot_overrides
    ADD COLUMN occupancy_id UUID,
    ADD COLUMN occupancy_source_id UUID,
    ADD COLUMN occupancy_source_type VARCHAR(30),
    ADD CONSTRAINT ck_field_slot_overrides_occupancy_source_type CHECK (
        occupancy_source_type IS NULL
        OR occupancy_source_type IN ('OWNER_BLOCK', 'CLOSURE')
    ),
    ADD CONSTRAINT uk_field_slot_overrides_occupancy_id UNIQUE (occupancy_id),
    ADD CONSTRAINT uk_field_slot_overrides_occupancy_source_identity
        UNIQUE (occupancy_source_id, occupancy_source_type),
    ADD CONSTRAINT fk_field_slot_overrides_occupancy_source
        FOREIGN KEY (occupancy_id, occupancy_source_id, occupancy_source_type)
        REFERENCES field_slot_occupancies (id, source_id, source_type)
        MATCH FULL
        DEFERRABLE INITIALLY DEFERRED;

-- A quarantine is a durable domain source for a conservative protection
-- claim. S1-02 will populate these cases and their booking membership after
-- preflight; V29 intentionally fabricates no cases or occupancy rows.
CREATE TABLE legacy_occupancy_cases (
    id UUID PRIMARY KEY,
    occupancy_id UUID NOT NULL UNIQUE,
    source_type VARCHAR(30) NOT NULL DEFAULT 'LEGACY_QUARANTINE',
    field_id BIGINT NOT NULL,
    booking_date DATE NOT NULL,
    case_kind VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    review_reference VARCHAR(120) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    resolution_reason VARCHAR(500),
    CONSTRAINT fk_legacy_occupancy_cases_field
        FOREIGN KEY (field_id) REFERENCES fields (id) ON DELETE RESTRICT,
    CONSTRAINT fk_legacy_occupancy_cases_occupancy_source
        FOREIGN KEY (occupancy_id, id, source_type)
        REFERENCES field_slot_occupancies (id, source_id, source_type)
        MATCH FULL
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_legacy_occupancy_cases_source_type CHECK (
        source_type = 'LEGACY_QUARANTINE'
    ),
    CONSTRAINT ck_legacy_occupancy_cases_kind CHECK (
        case_kind IN ('CONFLICT_GROUP', 'UNKNOWN_RANGE')
    ),
    CONSTRAINT ck_legacy_occupancy_cases_status CHECK (
        status IN ('OPEN', 'RESOLVED')
    ),
    CONSTRAINT ck_legacy_occupancy_cases_reference CHECK (
        BTRIM(review_reference) <> ''
    ),
    CONSTRAINT ck_legacy_occupancy_cases_resolution CHECK (
        (status = 'OPEN' AND resolved_at IS NULL AND resolution_reason IS NULL)
        OR (status = 'RESOLVED' AND resolved_at IS NOT NULL
            AND BTRIM(resolution_reason) <> '')
    )
);

CREATE TABLE legacy_occupancy_case_bookings (
    case_id UUID NOT NULL,
    booking_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (case_id, booking_id),
    CONSTRAINT fk_legacy_occupancy_case_bookings_case
        FOREIGN KEY (case_id) REFERENCES legacy_occupancy_cases (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_legacy_occupancy_case_bookings_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id)
        ON DELETE RESTRICT,
    CONSTRAINT uk_legacy_occupancy_case_bookings_booking UNIQUE (booking_id)
);

CREATE FUNCTION assert_field_slot_occupancy_consistency(checked_occupancy_id UUID)
RETURNS VOID
LANGUAGE plpgsql
AS $$
DECLARE
    occupancy_record field_slot_occupancies%ROWTYPE;
    booking_record RECORD;
    override_record RECORD;
    case_record RECORD;
    domain_is_active BOOLEAN;
    expected_start_at TIMESTAMPTZ;
    expected_end_at TIMESTAMPTZ;
    case_booking_count BIGINT;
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
        SELECT b.*, template.slot_plan_id AS actual_slot_plan_id
        INTO booking_record
        FROM bookings b
        LEFT JOIN field_slot_templates template ON template.id = b.slot_template_id
        WHERE b.occupancy_id = occupancy_record.id
          AND b.occupancy_source_id = occupancy_record.source_id
          AND b.occupancy_source_type = occupancy_record.source_type;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy booking source is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

		IF booking_record.field_id IS DISTINCT FROM occupancy_record.field_id
                OR booking_record.booking_date IS DISTINCT FROM occupancy_record.booking_date
                OR booking_record.start_at IS DISTINCT FROM occupancy_record.start_at
                OR booking_record.end_at IS DISTINCT FROM occupancy_record.end_at
                OR booking_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
                OR booking_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
            RAISE EXCEPTION 'occupancy booking identity or canonical range does not match its source'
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
    ELSIF occupancy_record.source_type IN ('OWNER_BLOCK', 'CLOSURE') THEN
        SELECT override_row.*, template.slot_plan_id AS actual_slot_plan_id,
               template.start_time AS template_start_time,
               template.end_time AS template_end_time
        INTO override_record
        FROM field_slot_overrides override_row
        LEFT JOIN field_slot_templates template
            ON template.id = override_row.slot_template_id
        WHERE override_row.occupancy_id = occupancy_record.id
          AND override_row.occupancy_source_id = occupancy_record.source_id
          AND override_row.occupancy_source_type = occupancy_record.source_type;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy override source is missing'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        IF override_record.field_id IS DISTINCT FROM occupancy_record.field_id
                OR override_record.specific_date IS DISTINCT FROM occupancy_record.booking_date
                OR override_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
                OR override_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
            RAISE EXCEPTION 'occupancy override identity does not match its source'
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
            RAISE EXCEPTION 'occupancy override canonical range does not match its source'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

		IF occupancy_record.source_type = 'OWNER_BLOCK' THEN
			IF override_record.override_scope <> 'SLOT' THEN
                RAISE EXCEPTION 'owner block occupancy requires a fixed slot source'
                    USING ERRCODE = '23514',
					      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
			END IF;
			IF override_record.availability_status NOT IN (
					'AVAILABLE', 'BLOCKED', 'MAINTENANCE') THEN
				RAISE EXCEPTION 'occupancy owner-block status is invalid for its source type'
					USING ERRCODE = '23514',
					      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
			END IF;
			domain_is_active := override_record.availability_status IN (
				'BLOCKED', 'MAINTENANCE'
			);
		ELSE
			IF override_record.availability_status NOT IN ('AVAILABLE', 'CLOSED') THEN
				RAISE EXCEPTION 'occupancy closure status is invalid for its source type'
					USING ERRCODE = '23514',
					      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
			END IF;
			domain_is_active := override_record.availability_status = 'CLOSED';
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

        SELECT COUNT(*) INTO case_booking_count
        FROM legacy_occupancy_case_bookings mapping
        WHERE mapping.case_id = case_record.id;

        IF case_booking_count = 0 THEN
            RAISE EXCEPTION 'occupancy quarantine requires at least one durable booking mapping'
                USING ERRCODE = '23514',
                      CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;

        domain_is_active := case_record.status = 'OPEN';
    END IF;

    IF domain_is_active IS DISTINCT FROM (occupancy_record.released_at IS NULL) THEN
        RAISE EXCEPTION 'occupancy lifecycle does not match active state of its source'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_field_slot_occupancies_lifecycle_consistency';
    END IF;
END;
$$;

CREATE FUNCTION validate_field_slot_occupancy_consistency()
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

CREATE CONSTRAINT TRIGGER trg_field_slot_occupancies_consistent
AFTER INSERT OR UPDATE OR DELETE ON field_slot_occupancies
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE CONSTRAINT TRIGGER trg_bookings_occupancy_consistent
AFTER INSERT OR UPDATE OR DELETE ON bookings
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE CONSTRAINT TRIGGER trg_field_slot_overrides_occupancy_consistent
AFTER INSERT OR UPDATE OR DELETE ON field_slot_overrides
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE CONSTRAINT TRIGGER trg_legacy_occupancy_cases_consistent
AFTER INSERT OR UPDATE OR DELETE ON legacy_occupancy_cases
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE CONSTRAINT TRIGGER trg_legacy_occupancy_case_bookings_consistent
AFTER INSERT OR UPDATE OR DELETE ON legacy_occupancy_case_bookings
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE FUNCTION prevent_field_slot_occupancy_history_rewrite()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'occupancy history cannot be deleted'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_field_slot_occupancies_history_immutable';
    END IF;

    IF ROW(
        OLD.id, OLD.field_id, OLD.booking_date, OLD.slot_plan_id,
        OLD.slot_template_id, OLD.start_at, OLD.end_at, OLD.source_type,
        OLD.source_id, OLD.created_at, OLD.created_actor_type, OLD.created_by,
        OLD.correlation_id
    ) IS DISTINCT FROM ROW(
        NEW.id, NEW.field_id, NEW.booking_date, NEW.slot_plan_id,
        NEW.slot_template_id, NEW.start_at, NEW.end_at, NEW.source_type,
        NEW.source_id, NEW.created_at, NEW.created_actor_type, NEW.created_by,
        NEW.correlation_id
    ) THEN
        RAISE EXCEPTION 'occupancy identity and canonical range are immutable'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_field_slot_occupancies_history_immutable';
    END IF;

    IF OLD.released_at IS NOT NULL AND ROW(
        OLD.released_at, OLD.released_actor_type, OLD.released_by,
        OLD.release_reason, OLD.release_correlation_id
    ) IS DISTINCT FROM ROW(
        NEW.released_at, NEW.released_actor_type, NEW.released_by,
        NEW.release_reason, NEW.release_correlation_id
    ) THEN
        RAISE EXCEPTION 'released occupancy lifecycle is immutable'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_field_slot_occupancies_history_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_field_slot_occupancies_history_immutable
BEFORE UPDATE OR DELETE ON field_slot_occupancies
FOR EACH ROW EXECUTE FUNCTION prevent_field_slot_occupancy_history_rewrite();
