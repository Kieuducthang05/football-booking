-- S1-02.  This is deliberately an expand/backfill migration: it does not add
-- either of the active occupancy constraints owned by S1-03.
--
-- Every UUID below is derived from an immutable legacy identity.  That makes a
-- replay/recovery evaluation deterministic and avoids changing source identity.

CREATE TABLE legacy_occupancy_preflight_reports (
    run_key VARCHAR(80) PRIMARY KEY,
    generated_at TIMESTAMPTZ NOT NULL,
    candidate_checksum VARCHAR(64) NOT NULL,
    total_candidate_rows BIGINT NOT NULL,
    exact_fixed_slot_rows BIGINT NOT NULL,
    protective_range_rows BIGINT NOT NULL,
    inactive_rows BIGINT NOT NULL,
    unknown_range_rows BIGINT NOT NULL,
    conflicting_active_rows BIGINT NOT NULL,
    already_backfilled_rows BIGINT NOT NULL,
    quarantine_rows BIGINT NOT NULL,
    CONSTRAINT ck_legacy_occupancy_preflight_counts CHECK (
        total_candidate_rows >= 0 AND exact_fixed_slot_rows >= 0
        AND protective_range_rows >= 0 AND inactive_rows >= 0
        AND unknown_range_rows >= 0 AND conflicting_active_rows >= 0
        AND already_backfilled_rows >= 0 AND quarantine_rows >= 0
    )
);

CREATE TABLE legacy_occupancy_backfill_readiness (
    run_key VARCHAR(80) PRIMARY KEY,
    evaluated_at TIMESTAMPTZ NOT NULL,
    active_non_quarantined_rows BIGINT NOT NULL,
    active_non_quarantined_represented_rows BIGINT NOT NULL,
    unresolved_quarantine_cases BIGINT NOT NULL,
    s1_03_ready BOOLEAN NOT NULL,
    CONSTRAINT fk_legacy_occupancy_backfill_readiness_report
        FOREIGN KEY (run_key) REFERENCES legacy_occupancy_preflight_reports (run_key)
        ON DELETE RESTRICT,
    CONSTRAINT ck_legacy_occupancy_backfill_readiness_counts CHECK (
        active_non_quarantined_rows >= 0
        AND active_non_quarantined_represented_rows >= 0
        AND active_non_quarantined_represented_rows <= active_non_quarantined_rows
        AND unresolved_quarantine_cases >= 0
    ),
    CONSTRAINT ck_legacy_occupancy_backfill_readiness_state CHECK (
        s1_03_ready = (active_non_quarantined_rows = active_non_quarantined_represented_rows
            AND unresolved_quarantine_cases = 0)
    )
);

-- The V29 model intentionally had booking membership only.  Overrides are also
-- historical sources, so a quarantine must be able to retain their identity.
CREATE TABLE legacy_occupancy_case_overrides (
    case_id UUID NOT NULL,
    override_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (case_id, override_id),
    CONSTRAINT fk_legacy_occupancy_case_overrides_case
        FOREIGN KEY (case_id) REFERENCES legacy_occupancy_cases (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_legacy_occupancy_case_overrides_override
        FOREIGN KEY (override_id) REFERENCES field_slot_overrides (id)
        ON DELETE RESTRICT,
    CONSTRAINT uk_legacy_occupancy_case_overrides_override UNIQUE (override_id)
);

-- A case is valid when it is linked to at least one preserved legacy source.
-- Retain the V29 booking mapping check and extend it for override membership.
CREATE OR REPLACE FUNCTION assert_field_slot_occupancy_consistency(checked_occupancy_id UUID)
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
    case_source_count BIGINT;
BEGIN
    SELECT * INTO occupancy_record FROM field_slot_occupancies WHERE id = checked_occupancy_id;
    IF NOT FOUND THEN RETURN; END IF;

    IF occupancy_record.source_type IN ('ONLINE_BOOKING', 'OFFLINE_BOOKING', 'LEGACY_BOOKING') THEN
        SELECT b.*, template.slot_plan_id AS actual_slot_plan_id INTO booking_record
        FROM bookings b LEFT JOIN field_slot_templates template ON template.id = b.slot_template_id
        WHERE b.occupancy_id = occupancy_record.id
          AND b.occupancy_source_id = occupancy_record.source_id
          AND b.occupancy_source_type = occupancy_record.source_type;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy booking source is missing'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF booking_record.field_id IS DISTINCT FROM occupancy_record.field_id
           OR booking_record.booking_date IS DISTINCT FROM occupancy_record.booking_date
           OR booking_record.start_at IS DISTINCT FROM occupancy_record.start_at
           OR booking_record.end_at IS DISTINCT FROM occupancy_record.end_at
           OR booking_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
           OR booking_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
            RAISE EXCEPTION 'occupancy booking identity or canonical range does not match its source'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF (occupancy_record.source_type = 'ONLINE_BOOKING' AND booking_record.status NOT IN ('PENDING_PAYMENT','CONFIRMED','CANCELLED','EXPIRED','COMPLETED'))
           OR (occupancy_record.source_type = 'OFFLINE_BOOKING' AND booking_record.status NOT IN ('CONFIRMED','CANCELLED','COMPLETED')) THEN
            RAISE EXCEPTION 'occupancy booking status is invalid for its source type'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        domain_is_active := booking_record.status IN ('PENDING_PAYMENT','PENDING_CONFIRMATION','CONFIRMED');
    ELSIF occupancy_record.source_type IN ('OWNER_BLOCK', 'CLOSURE') THEN
        SELECT o.*, t.slot_plan_id AS actual_slot_plan_id, t.start_time AS template_start_time,
               t.end_time AS template_end_time INTO override_record
        FROM field_slot_overrides o LEFT JOIN field_slot_templates t ON t.id = o.slot_template_id
        WHERE o.occupancy_id = occupancy_record.id
          AND o.occupancy_source_id = occupancy_record.source_id
          AND o.occupancy_source_type = occupancy_record.source_type;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy override source is missing'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF override_record.field_id IS DISTINCT FROM occupancy_record.field_id
           OR override_record.specific_date IS DISTINCT FROM occupancy_record.booking_date
           OR override_record.slot_template_id IS DISTINCT FROM occupancy_record.slot_template_id
           OR override_record.actual_slot_plan_id IS DISTINCT FROM occupancy_record.slot_plan_id THEN
            RAISE EXCEPTION 'occupancy override identity does not match its source'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF override_record.override_scope = 'SLOT' THEN
            expected_start_at := (override_record.specific_date + override_record.template_start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh';
            expected_end_at := (override_record.specific_date + override_record.template_end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh';
        ELSE
            expected_start_at := override_record.specific_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh';
            expected_end_at := (override_record.specific_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh';
        END IF;
        IF occupancy_record.start_at IS DISTINCT FROM expected_start_at
           OR occupancy_record.end_at IS DISTINCT FROM expected_end_at THEN
            RAISE EXCEPTION 'occupancy override canonical range does not match its source'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF occupancy_record.source_type = 'OWNER_BLOCK' THEN
            IF override_record.override_scope <> 'SLOT' OR override_record.availability_status NOT IN ('AVAILABLE','BLOCKED','MAINTENANCE') THEN
                RAISE EXCEPTION 'occupancy owner-block source is invalid'
                    USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;
            domain_is_active := override_record.availability_status IN ('BLOCKED','MAINTENANCE');
        ELSE
            IF override_record.availability_status NOT IN ('AVAILABLE','CLOSED') THEN
                RAISE EXCEPTION 'occupancy closure source is invalid'
                    USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
            END IF;
            domain_is_active := override_record.availability_status = 'CLOSED';
        END IF;
    ELSE
        SELECT * INTO case_record FROM legacy_occupancy_cases c
        WHERE c.occupancy_id = occupancy_record.id AND c.id = occupancy_record.source_id
          AND c.source_type = occupancy_record.source_type;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'occupancy quarantine source is missing'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        IF case_record.field_id IS DISTINCT FROM occupancy_record.field_id
           OR case_record.booking_date IS DISTINCT FROM occupancy_record.booking_date THEN
            RAISE EXCEPTION 'occupancy quarantine scope does not match its source'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        SELECT (SELECT count(*) FROM legacy_occupancy_case_bookings b WHERE b.case_id = case_record.id)
             + (SELECT count(*) FROM legacy_occupancy_case_overrides o WHERE o.case_id = case_record.id)
        INTO case_source_count;
        IF case_source_count = 0 THEN
            RAISE EXCEPTION 'occupancy quarantine requires at least one durable source mapping'
                USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_source_consistency';
        END IF;
        domain_is_active := case_record.status = 'OPEN';
    END IF;
    IF domain_is_active IS DISTINCT FROM (occupancy_record.released_at IS NULL) THEN
        RAISE EXCEPTION 'occupancy lifecycle does not match active state of its source'
            USING ERRCODE = '23514', CONSTRAINT = 'ck_field_slot_occupancies_lifecycle_consistency';
    END IF;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_legacy_occupancy_case_overrides_consistent
AFTER INSERT OR UPDATE OR DELETE ON legacy_occupancy_case_overrides
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW EXECUTE FUNCTION validate_field_slot_occupancy_consistency();

CREATE TEMP TABLE s1_02_booking_candidates ON COMMIT DROP AS
WITH active AS (
    SELECT b.id, b.field_id, b.booking_date, b.start_at, b.end_at, b.created_at,
           b.slot_template_id,
           (SELECT count(*) FROM field_slot_templates t
              JOIN field_slot_plans p ON p.id = t.slot_plan_id
             WHERE p.field_id = b.field_id
               AND t.start_time = (b.start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time
               AND t.end_time = (b.end_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time) AS template_matches,
           (SELECT min(t.id) FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
             WHERE p.field_id = b.field_id
               AND t.start_time = (b.start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time
               AND t.end_time = (b.end_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time) AS matched_template_id,
           (SELECT min(p.id) FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
             WHERE p.field_id = b.field_id
               AND t.start_time = (b.start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time
               AND t.end_time = (b.end_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::time) AS matched_plan_id
    FROM bookings b
    WHERE b.status IN ('PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED')
)
SELECT *, CASE
    WHEN start_at IS NULL OR end_at IS NULL OR start_at >= end_at
      OR booking_date <> (start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date THEN 'UNKNOWN'
    WHEN template_matches > 1 THEN 'AMBIGUOUS'
    -- V29's deferred source-consistency guard requires the historical booking
    -- to carry the same template identity.  A range that merely resembles a
    -- current template is therefore protective, not an invented exact mapping.
    WHEN template_matches = 1 AND slot_template_id = matched_template_id THEN 'EXACT'
    -- A fixed-slot reference that cannot be reconciled with its own canonical
    -- range is ambiguous evidence, not a range we may silently relabel.
    WHEN slot_template_id IS NOT NULL THEN 'AMBIGUOUS'
    ELSE 'RANGE'
END AS classification
FROM active;

-- Build one graph for every range that is known safely, regardless of source.
-- A booking-versus-closure/block overlap is no more eligible for an automatic
-- winner than a booking-versus-booking overlap.
CREATE TEMP TABLE s1_02_known_candidates ON COMMIT DROP AS
SELECT 'BOOKING:' || id AS candidate_key, 'BOOKING' AS candidate_kind, id AS source_row_id,
       field_id, booking_date, start_at, end_at
FROM s1_02_booking_candidates
WHERE classification <> 'UNKNOWN'
UNION ALL
SELECT 'OVERRIDE:' || o.id, 'OVERRIDE', o.id, o.field_id, o.specific_date,
       CASE WHEN o.override_scope = 'SLOT'
            THEN (o.specific_date + t.start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh'
            ELSE o.specific_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh' END,
       CASE WHEN o.override_scope = 'SLOT'
            THEN (o.specific_date + t.end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh'
            ELSE (o.specific_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh' END
FROM field_slot_overrides o
LEFT JOIN field_slot_templates t ON t.id = o.slot_template_id
LEFT JOIN field_slot_plans p ON p.id = t.slot_plan_id AND p.field_id = o.field_id
WHERE ((o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
    OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))
  AND (o.override_scope = 'FULL_DAY' OR p.id IS NOT NULL);

CREATE TEMP TABLE s1_02_conflicted_candidates ON COMMIT DROP AS
WITH RECURSIVE edges AS (
    SELECT a.candidate_key AS left_key, b.candidate_key AS right_key
    FROM s1_02_known_candidates a JOIN s1_02_known_candidates b
      ON a.field_id = b.field_id AND a.booking_date = b.booking_date
     AND a.candidate_key <> b.candidate_key
     AND a.start_at < b.end_at AND a.end_at > b.start_at
), reach(root_key, member_key) AS (
    SELECT candidate_key, candidate_key FROM s1_02_known_candidates
    UNION
    SELECT reach.root_key, edges.right_key FROM reach JOIN edges ON edges.left_key = reach.member_key
), grouped AS (
    SELECT member_key, min(root_key) AS group_id FROM reach GROUP BY member_key
), sizes AS (
    SELECT group_id, count(*) AS member_count FROM grouped GROUP BY group_id
)
SELECT candidates.candidate_key, candidates.candidate_kind, candidates.source_row_id,
       grouped.group_id
FROM grouped
JOIN sizes USING (group_id)
JOIN s1_02_known_candidates candidates ON candidates.candidate_key = grouped.member_key
WHERE sizes.member_count > 1;

-- Persist the deterministic preflight before this migration writes a day guard,
-- occupancy, domain link or quarantine.  The same keyed insert at the end is
-- intentionally a no-op and makes the data phase safe if it is extracted for
-- replay by the migration runner.
INSERT INTO legacy_occupancy_preflight_reports (
    run_key, generated_at, candidate_checksum, total_candidate_rows,
    exact_fixed_slot_rows, protective_range_rows, inactive_rows, unknown_range_rows,
    conflicting_active_rows, already_backfilled_rows, quarantine_rows)
SELECT 'S1-02-V1', CURRENT_TIMESTAMP,
       md5(coalesce(string_agg('BOOKING:' || id || ':' || classification, ',' ORDER BY id), '')
           || '|' || coalesce((SELECT string_agg(
               'OVERRIDE:' || o.id || ':' || o.override_scope || ':' || o.availability_status,
               ',' ORDER BY o.id) FROM field_slot_overrides o), '')),
       (SELECT count(*) FROM bookings) + (SELECT count(*) FROM field_slot_overrides),
       count(*) FILTER (WHERE classification = 'EXACT'),
       count(*) FILTER (WHERE classification = 'RANGE'),
       (SELECT count(*) FROM bookings WHERE status IN ('CANCELLED','EXPIRED','REJECTED','COMPLETED'))
           + (SELECT count(*) FROM field_slot_overrides o WHERE NOT (
               (o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
               OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))),
       count(*) FILTER (WHERE classification IN ('UNKNOWN','AMBIGUOUS')) + (
           SELECT count(*) FROM field_slot_overrides o
           WHERE o.override_scope = 'SLOT'
             AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
             AND NOT EXISTS (
                 SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
                 WHERE t.id = o.slot_template_id AND p.field_id = o.field_id)),
       (SELECT count(*) FROM s1_02_conflicted_candidates),
       (SELECT count(*) FROM bookings WHERE occupancy_id IS NOT NULL)
           + (SELECT count(*) FROM field_slot_overrides WHERE occupancy_id IS NOT NULL),
       count(*) FILTER (WHERE classification IN ('UNKNOWN','AMBIGUOUS') AND NOT EXISTS (
           SELECT 1 FROM s1_02_conflicted_candidates conflict
           WHERE conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = s1_02_booking_candidates.id))
           + (SELECT count(*) FROM s1_02_conflicted_candidates) + (
           SELECT count(*) FROM field_slot_overrides o
           WHERE o.override_scope = 'SLOT'
             AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
             AND NOT EXISTS (
                 SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
                 WHERE t.id = o.slot_template_id AND p.field_id = o.field_id))
FROM s1_02_booking_candidates
ON CONFLICT (run_key) DO NOTHING;

WITH expected_sources AS (
    SELECT 'BOOKING' AS source_kind, c.id AS source_row_id
    FROM s1_02_booking_candidates c
    WHERE c.classification IN ('EXACT', 'RANGE')
      AND NOT EXISTS (
          SELECT 1 FROM s1_02_conflicted_candidates conflict
          WHERE conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id)
    UNION ALL
    SELECT 'OVERRIDE', o.id
    FROM field_slot_overrides o
    WHERE ((o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
        OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))
      AND (o.override_scope = 'FULL_DAY' OR EXISTS (
          SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
          WHERE t.id = o.slot_template_id AND p.field_id = o.field_id))
      AND NOT EXISTS (
          SELECT 1 FROM s1_02_conflicted_candidates conflict
          WHERE conflict.candidate_kind = 'OVERRIDE' AND conflict.source_row_id = o.id)
), coverage AS (
    SELECT count(*) AS expected_count,
           count(*) FILTER (WHERE (source_kind = 'BOOKING' AND EXISTS (
               SELECT 1 FROM bookings b WHERE b.id = source_row_id AND b.occupancy_id IS NOT NULL))
             OR (source_kind = 'OVERRIDE' AND EXISTS (
               SELECT 1 FROM field_slot_overrides o WHERE o.id = source_row_id AND o.occupancy_id IS NOT NULL)))
               AS represented_count
    FROM expected_sources
), cases AS (
    SELECT count(*) AS open_case_count FROM legacy_occupancy_cases WHERE status = 'OPEN'
)
INSERT INTO legacy_occupancy_backfill_readiness (
    run_key, evaluated_at, active_non_quarantined_rows,
    active_non_quarantined_represented_rows, unresolved_quarantine_cases, s1_03_ready)
SELECT 'S1-02-V1', CURRENT_TIMESTAMP, coverage.expected_count, coverage.represented_count,
       cases.open_case_count,
       coverage.expected_count = coverage.represented_count AND cases.open_case_count = 0
FROM coverage CROSS JOIN cases
ON CONFLICT (run_key) DO NOTHING;

-- Day guards are immutable identities and can safely be inserted idempotently.
INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
SELECT DISTINCT field_id, booking_date, CURRENT_TIMESTAMP FROM s1_02_booking_candidates
ON CONFLICT (field_id, booking_date) DO NOTHING;

-- Non-conflicting, known bookings retain their canonical range.  Exact mappings
-- carry plan/template; all other valid ranges remain protective ranges.
INSERT INTO field_slot_occupancies (
    id, field_id, booking_date, slot_plan_id, slot_template_id, start_at, end_at,
    source_type, source_id, created_at, created_actor_type, correlation_id)
SELECT md5('S1-02:OCCUPANCY:BOOKING:' || c.id)::uuid,
       c.field_id, c.booking_date,
       CASE WHEN c.classification = 'EXACT' THEN c.matched_plan_id END,
       CASE WHEN c.classification = 'EXACT' THEN c.matched_template_id END,
       c.start_at, c.end_at, 'LEGACY_BOOKING',
       md5('S1-02:SOURCE:BOOKING:' || c.id)::uuid,
       CURRENT_TIMESTAMP, 'MIGRATION', md5('S1-02:CORRELATION:BOOKING:' || c.id)::uuid
FROM s1_02_booking_candidates c
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id
WHERE c.classification IN ('EXACT', 'RANGE') AND conflict.candidate_key IS NULL
ON CONFLICT (id) DO NOTHING;

UPDATE bookings b
SET occupancy_id = md5('S1-02:OCCUPANCY:BOOKING:' || b.id)::uuid,
    occupancy_source_id = md5('S1-02:SOURCE:BOOKING:' || b.id)::uuid,
    occupancy_source_type = 'LEGACY_BOOKING'
FROM s1_02_booking_candidates c
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id
WHERE b.id = c.id AND c.classification IN ('EXACT', 'RANGE') AND conflict.candidate_key IS NULL
  AND b.occupancy_id IS NULL;

-- A connected overlap group is represented by exactly one conservative range;
-- none of its members is selected as the winner or linked as normal occupancy.
INSERT INTO legacy_occupancy_cases (
    id, occupancy_id, field_id, booking_date, case_kind, review_reference, created_at)
SELECT md5('S1-02:CASE:CONFLICT:' || conflict.group_id)::uuid,
       md5('S1-02:OCCUPANCY:CONFLICT:' || conflict.group_id)::uuid,
       min(c.field_id), min(c.booking_date), 'CONFLICT_GROUP',
       'S1-02-CONFLICT-' || conflict.group_id, CURRENT_TIMESTAMP
FROM s1_02_conflicted_candidates conflict
JOIN s1_02_known_candidates c ON c.candidate_key = conflict.candidate_key
GROUP BY conflict.group_id
ON CONFLICT (id) DO NOTHING;

INSERT INTO field_slot_occupancies (
    id, field_id, booking_date, start_at, end_at, source_type, source_id,
    created_at, created_actor_type, correlation_id)
SELECT md5('S1-02:OCCUPANCY:CONFLICT:' || conflict.group_id)::uuid,
       min(c.field_id), min(c.booking_date), min(c.start_at), max(c.end_at),
       'LEGACY_QUARANTINE', md5('S1-02:CASE:CONFLICT:' || conflict.group_id)::uuid,
       CURRENT_TIMESTAMP, 'MIGRATION', md5('S1-02:CORRELATION:CONFLICT:' || conflict.group_id)::uuid
FROM s1_02_conflicted_candidates conflict
JOIN s1_02_known_candidates c ON c.candidate_key = conflict.candidate_key
GROUP BY conflict.group_id
ON CONFLICT (id) DO NOTHING;

INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
SELECT md5('S1-02:CASE:CONFLICT:' || conflict.group_id)::uuid, conflict.source_row_id, CURRENT_TIMESTAMP
FROM s1_02_conflicted_candidates conflict
WHERE conflict.candidate_kind = 'BOOKING'
ON CONFLICT (case_id, booking_id) DO NOTHING;

INSERT INTO legacy_occupancy_case_overrides (case_id, override_id, created_at)
SELECT md5('S1-02:CASE:CONFLICT:' || conflict.group_id)::uuid,
       conflict.source_row_id, CURRENT_TIMESTAMP
FROM s1_02_conflicted_candidates conflict
WHERE conflict.candidate_kind = 'OVERRIDE'
ON CONFLICT (case_id, override_id) DO NOTHING;

-- Missing/ambiguous evidence is never reconstructed.  A full business-day
-- quarantine fence makes the known field/date fail closed for manual review.
INSERT INTO legacy_occupancy_cases (
    id, occupancy_id, field_id, booking_date, case_kind, review_reference, created_at)
SELECT md5('S1-02:CASE:UNKNOWN:' || c.id)::uuid,
       md5('S1-02:OCCUPANCY:UNKNOWN:' || c.id)::uuid,
       c.field_id, c.booking_date, 'UNKNOWN_RANGE', 'S1-02-UNKNOWN-' || c.id, CURRENT_TIMESTAMP
FROM s1_02_booking_candidates c
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id
WHERE c.classification IN ('UNKNOWN', 'AMBIGUOUS') AND conflict.candidate_key IS NULL
ON CONFLICT (id) DO NOTHING;

INSERT INTO field_slot_occupancies (
    id, field_id, booking_date, start_at, end_at, source_type, source_id,
    created_at, created_actor_type, correlation_id)
SELECT md5('S1-02:OCCUPANCY:UNKNOWN:' || c.id)::uuid,
       c.field_id, c.booking_date,
       c.booking_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
       (c.booking_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
       'LEGACY_QUARANTINE', md5('S1-02:CASE:UNKNOWN:' || c.id)::uuid,
       CURRENT_TIMESTAMP, 'MIGRATION', md5('S1-02:CORRELATION:UNKNOWN:' || c.id)::uuid
FROM s1_02_booking_candidates c
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id
WHERE c.classification IN ('UNKNOWN', 'AMBIGUOUS') AND conflict.candidate_key IS NULL
ON CONFLICT (id) DO NOTHING;

INSERT INTO legacy_occupancy_case_bookings (case_id, booking_id, created_at)
SELECT md5('S1-02:CASE:UNKNOWN:' || c.id)::uuid, c.id, CURRENT_TIMESTAMP
FROM s1_02_booking_candidates c
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id
WHERE c.classification IN ('UNKNOWN', 'AMBIGUOUS') AND conflict.candidate_key IS NULL
ON CONFLICT (case_id, booking_id) DO NOTHING;

-- Overrides are historical sources too.  Valid slot blocks/closures use their
-- canonical template range; full-day closures retain their entire local day.
INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
SELECT DISTINCT o.field_id, o.specific_date, CURRENT_TIMESTAMP
FROM field_slot_overrides o
WHERE (o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
   OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED'))
ON CONFLICT (field_id, booking_date) DO NOTHING;

-- A slot override whose template does not belong to the claimed field has no
-- authoritative range for that field.  Preserve the override and fence the
-- whole known day rather than borrowing a template from another field.
INSERT INTO legacy_occupancy_cases (
    id, occupancy_id, field_id, booking_date, case_kind, review_reference, created_at)
SELECT md5('S1-02:CASE:OVERRIDE-UNKNOWN:' || o.id)::uuid,
       md5('S1-02:OCCUPANCY:OVERRIDE-UNKNOWN:' || o.id)::uuid,
       o.field_id, o.specific_date, 'UNKNOWN_RANGE',
       'S1-02-OVERRIDE-UNKNOWN-' || o.id, CURRENT_TIMESTAMP
FROM field_slot_overrides o
WHERE o.override_scope = 'SLOT'
  AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
  AND NOT EXISTS (
      SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
      WHERE t.id = o.slot_template_id AND p.field_id = o.field_id)
ON CONFLICT (id) DO NOTHING;

INSERT INTO field_slot_occupancies (
    id, field_id, booking_date, start_at, end_at, source_type, source_id,
    created_at, created_actor_type, correlation_id)
SELECT md5('S1-02:OCCUPANCY:OVERRIDE-UNKNOWN:' || o.id)::uuid,
       o.field_id, o.specific_date,
       o.specific_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
       (o.specific_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh',
       'LEGACY_QUARANTINE', md5('S1-02:CASE:OVERRIDE-UNKNOWN:' || o.id)::uuid,
       CURRENT_TIMESTAMP, 'MIGRATION',
       md5('S1-02:CORRELATION:OVERRIDE-UNKNOWN:' || o.id)::uuid
FROM field_slot_overrides o
WHERE o.override_scope = 'SLOT'
  AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
  AND NOT EXISTS (
      SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
      WHERE t.id = o.slot_template_id AND p.field_id = o.field_id)
ON CONFLICT (id) DO NOTHING;

INSERT INTO legacy_occupancy_case_overrides (case_id, override_id, created_at)
SELECT md5('S1-02:CASE:OVERRIDE-UNKNOWN:' || o.id)::uuid, o.id, CURRENT_TIMESTAMP
FROM field_slot_overrides o
WHERE o.override_scope = 'SLOT'
  AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
  AND NOT EXISTS (
      SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
      WHERE t.id = o.slot_template_id AND p.field_id = o.field_id)
ON CONFLICT (case_id, override_id) DO NOTHING;

INSERT INTO field_slot_occupancies (
    id, field_id, booking_date, slot_plan_id, slot_template_id, start_at, end_at,
    source_type, source_id, created_at, created_actor_type, correlation_id)
SELECT md5('S1-02:OCCUPANCY:OVERRIDE:' || o.id)::uuid,
       o.field_id, o.specific_date,
       CASE WHEN o.override_scope = 'SLOT' THEN p.id END,
       CASE WHEN o.override_scope = 'SLOT' THEN t.id END,
       CASE WHEN o.override_scope = 'SLOT' THEN (o.specific_date + t.start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh'
            ELSE o.specific_date::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh' END,
       CASE WHEN o.override_scope = 'SLOT' THEN (o.specific_date + t.end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh'
            ELSE (o.specific_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh' END,
       CASE WHEN o.availability_status IN ('BLOCKED','MAINTENANCE') THEN 'OWNER_BLOCK' ELSE 'CLOSURE' END,
       md5('S1-02:SOURCE:OVERRIDE:' || o.id)::uuid,
       CURRENT_TIMESTAMP, 'MIGRATION', md5('S1-02:CORRELATION:OVERRIDE:' || o.id)::uuid
FROM field_slot_overrides o
LEFT JOIN field_slot_templates t ON t.id = o.slot_template_id
LEFT JOIN field_slot_plans p ON p.id = t.slot_plan_id AND p.field_id = o.field_id
LEFT JOIN s1_02_conflicted_candidates conflict
  ON conflict.candidate_kind = 'OVERRIDE' AND conflict.source_row_id = o.id
WHERE ((o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
    OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))
  AND (o.override_scope = 'FULL_DAY' OR p.id IS NOT NULL)
  AND conflict.candidate_key IS NULL
ON CONFLICT (id) DO NOTHING;

UPDATE field_slot_overrides o
SET occupancy_id = md5('S1-02:OCCUPANCY:OVERRIDE:' || o.id)::uuid,
    occupancy_source_id = md5('S1-02:SOURCE:OVERRIDE:' || o.id)::uuid,
    occupancy_source_type = CASE WHEN o.availability_status IN ('BLOCKED','MAINTENANCE') THEN 'OWNER_BLOCK' ELSE 'CLOSURE' END
WHERE o.occupancy_id IS NULL
  AND ((o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
    OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))
  AND (o.override_scope = 'FULL_DAY' OR EXISTS (
      SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
      WHERE t.id = o.slot_template_id AND p.field_id = o.field_id))
  AND NOT EXISTS (
      SELECT 1 FROM s1_02_conflicted_candidates conflict
      WHERE conflict.candidate_kind = 'OVERRIDE' AND conflict.source_row_id = o.id);

WITH expected_sources AS (
    SELECT 'BOOKING' AS source_kind, c.id AS source_row_id
    FROM s1_02_booking_candidates c
    WHERE c.classification IN ('EXACT', 'RANGE')
      AND NOT EXISTS (
          SELECT 1 FROM s1_02_conflicted_candidates conflict
          WHERE conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = c.id)
    UNION ALL
    SELECT 'OVERRIDE', o.id
    FROM field_slot_overrides o
    WHERE ((o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
        OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))
      AND (o.override_scope = 'FULL_DAY' OR EXISTS (
          SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
          WHERE t.id = o.slot_template_id AND p.field_id = o.field_id))
      AND NOT EXISTS (
          SELECT 1 FROM s1_02_conflicted_candidates conflict
          WHERE conflict.candidate_kind = 'OVERRIDE' AND conflict.source_row_id = o.id)
), coverage AS (
    SELECT count(*) AS expected_count,
           count(*) FILTER (WHERE (source_kind = 'BOOKING' AND EXISTS (
               SELECT 1 FROM bookings b WHERE b.id = source_row_id AND b.occupancy_id IS NOT NULL))
             OR (source_kind = 'OVERRIDE' AND EXISTS (
               SELECT 1 FROM field_slot_overrides o WHERE o.id = source_row_id AND o.occupancy_id IS NOT NULL)))
               AS represented_count
    FROM expected_sources
), cases AS (
    SELECT count(*) AS open_case_count FROM legacy_occupancy_cases WHERE status = 'OPEN'
)
UPDATE legacy_occupancy_backfill_readiness readiness
SET evaluated_at = CURRENT_TIMESTAMP,
    active_non_quarantined_rows = coverage.expected_count,
    active_non_quarantined_represented_rows = coverage.represented_count,
    unresolved_quarantine_cases = cases.open_case_count,
    s1_03_ready = (coverage.expected_count = coverage.represented_count
        AND cases.open_case_count = 0)
FROM coverage CROSS JOIN cases
WHERE readiness.run_key = 'S1-02-V1';

INSERT INTO legacy_occupancy_preflight_reports (
    run_key, generated_at, candidate_checksum, total_candidate_rows,
    exact_fixed_slot_rows, protective_range_rows, inactive_rows, unknown_range_rows,
    conflicting_active_rows, already_backfilled_rows, quarantine_rows)
SELECT 'S1-02-V1', CURRENT_TIMESTAMP,
       md5(coalesce(string_agg('BOOKING:' || id || ':' || classification, ',' ORDER BY id), '')
           || '|' || coalesce((SELECT string_agg(
               'OVERRIDE:' || o.id || ':' || o.override_scope || ':' || o.availability_status,
               ',' ORDER BY o.id) FROM field_slot_overrides o), '')),
       (SELECT count(*) FROM bookings) + (SELECT count(*) FROM field_slot_overrides),
       count(*) FILTER (WHERE classification = 'EXACT'),
       count(*) FILTER (WHERE classification = 'RANGE'),
       (SELECT count(*) FROM bookings WHERE status IN ('CANCELLED','EXPIRED','REJECTED','COMPLETED'))
           + (SELECT count(*) FROM field_slot_overrides o WHERE NOT (
               (o.override_scope = 'FULL_DAY' AND o.availability_status = 'CLOSED')
               OR (o.override_scope = 'SLOT' AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')))),
       count(*) FILTER (WHERE classification IN ('UNKNOWN','AMBIGUOUS')) + (
           SELECT count(*) FROM field_slot_overrides o
           WHERE o.override_scope = 'SLOT'
             AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
             AND NOT EXISTS (
                 SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
                 WHERE t.id = o.slot_template_id AND p.field_id = o.field_id)),
       (SELECT count(*) FROM s1_02_conflicted_candidates),
       (SELECT count(*) FROM bookings WHERE occupancy_id IS NOT NULL)
           + (SELECT count(*) FROM field_slot_overrides WHERE occupancy_id IS NOT NULL),
       count(*) FILTER (WHERE classification IN ('UNKNOWN','AMBIGUOUS') AND NOT EXISTS (
           SELECT 1 FROM s1_02_conflicted_candidates conflict
           WHERE conflict.candidate_kind = 'BOOKING' AND conflict.source_row_id = s1_02_booking_candidates.id))
           + (SELECT count(*) FROM s1_02_conflicted_candidates) + (
           SELECT count(*) FROM field_slot_overrides o
           WHERE o.override_scope = 'SLOT'
             AND o.availability_status IN ('BLOCKED','MAINTENANCE','CLOSED')
             AND NOT EXISTS (
                 SELECT 1 FROM field_slot_templates t JOIN field_slot_plans p ON p.id = t.slot_plan_id
                 WHERE t.id = o.slot_template_id AND p.field_id = o.field_id))
FROM s1_02_booking_candidates
ON CONFLICT (run_key) DO NOTHING;
