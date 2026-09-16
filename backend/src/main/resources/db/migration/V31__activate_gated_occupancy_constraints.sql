-- S1-03 strict activation gate.
--
-- Project-owner decision (2026-09-16): the target database must have an
-- affirmative S1-02 readiness record before either active occupancy
-- constraint may be installed.  PostgreSQL/Flyway runs this migration in one
-- transaction; do not use CREATE INDEX CONCURRENTLY here because it would
-- forfeit atomic rollback of the activation.

-- Freeze every table used by the gate while the transactional DDL is applied.
-- SHARE permits reads but prevents a legacy/domain writer from invalidating a
-- successful precondition between this check and constraint activation.
LOCK TABLE
    legacy_occupancy_backfill_readiness,
    legacy_occupancy_cases,
    legacy_occupancy_case_bookings,
    legacy_occupancy_case_overrides,
    bookings,
    field_slot_overrides,
    field_slot_occupancies
IN SHARE MODE;

DO $$
DECLARE
    readiness legacy_occupancy_backfill_readiness%ROWTYPE;
    live_open_cases BIGINT;
    uncovered_active_bookings BIGINT;
    uncovered_active_overrides BIGINT;
BEGIN
    SELECT * INTO readiness
    FROM legacy_occupancy_backfill_readiness
    WHERE run_key = 'S1-02-V1';

    IF NOT FOUND THEN
        RAISE EXCEPTION 'S1-03 readiness precondition failed: S1-02-V1 readiness record is missing'
            USING ERRCODE = 'P0001',
                  HINT = 'Run and verify the S1-02 preflight/backfill on this target database before retrying S1-03.';
    END IF;

    SELECT count(*) INTO live_open_cases
    FROM legacy_occupancy_cases
    WHERE status = 'OPEN';

    SELECT count(*) INTO uncovered_active_bookings
    FROM bookings booking
    WHERE booking.status IN ('PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED')
      AND booking.occupancy_id IS NULL
      AND NOT EXISTS (
          SELECT 1
          FROM legacy_occupancy_case_bookings mapping
          JOIN legacy_occupancy_cases legacy_case ON legacy_case.id = mapping.case_id
          JOIN field_slot_occupancies occupancy ON occupancy.id = legacy_case.occupancy_id
          WHERE mapping.booking_id = booking.id
            AND legacy_case.status = 'OPEN'
            AND occupancy.released_at IS NULL);

    SELECT count(*) INTO uncovered_active_overrides
    FROM field_slot_overrides override_row
    WHERE ((override_row.override_scope = 'FULL_DAY'
                AND override_row.availability_status = 'CLOSED')
        OR (override_row.override_scope = 'SLOT'
                AND override_row.availability_status IN ('BLOCKED', 'MAINTENANCE', 'CLOSED')))
      AND override_row.occupancy_id IS NULL
      AND NOT EXISTS (
          SELECT 1
          FROM legacy_occupancy_case_overrides mapping
          JOIN legacy_occupancy_cases legacy_case ON legacy_case.id = mapping.case_id
          JOIN field_slot_occupancies occupancy ON occupancy.id = legacy_case.occupancy_id
          WHERE mapping.override_id = override_row.id
            AND legacy_case.status = 'OPEN'
            AND occupancy.released_at IS NULL);

    IF readiness.s1_03_ready IS DISTINCT FROM TRUE
       OR readiness.active_non_quarantined_rows
            <> readiness.active_non_quarantined_represented_rows
       OR readiness.unresolved_quarantine_cases <> 0
       OR live_open_cases <> 0
       OR uncovered_active_bookings <> 0
       OR uncovered_active_overrides <> 0 THEN
        RAISE EXCEPTION
            'S1-03 readiness precondition failed: ready=%, expected=%, represented=%, recorded_open_cases=%, live_open_cases=%, uncovered_bookings=%, uncovered_overrides=%',
            readiness.s1_03_ready,
            readiness.active_non_quarantined_rows,
            readiness.active_non_quarantined_represented_rows,
            readiness.unresolved_quarantine_cases,
            live_open_cases,
            uncovered_active_bookings,
            uncovered_active_overrides
            USING ERRCODE = 'P0001',
                  HINT = 'Stop activation and review unresolved S1-02 readiness/quarantine evidence; do not auto-resolve legacy data.';
    END IF;
END;
$$;

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE UNIQUE INDEX ux_field_slot_occupancies_active_slot
    ON field_slot_occupancies (field_id, booking_date, slot_template_id)
    WHERE released_at IS NULL AND slot_template_id IS NOT NULL;

ALTER TABLE field_slot_occupancies
    ADD CONSTRAINT ex_field_slot_occupancies_active_range
    EXCLUDE USING gist (
        field_id WITH =,
        occupied_during WITH &&
    )
    WHERE (released_at IS NULL);
