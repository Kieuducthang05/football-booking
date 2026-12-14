-- Explicit BD-01 example, never a global default. No account/stadium creation or data deletion.
-- Same session: set app.seed.stadium_id and app.seed.owner_id before running this file.
-- BD-02 bootstrap must provision the DEMO marker on a dedicated demo database.
DO $$
DECLARE
    stadium BIGINT := current_setting('app.seed.stadium_id')::BIGINT;
    owner_user BIGINT := current_setting('app.seed.owner_id')::BIGINT;
    marker BOOLEAN;
    example JSONB := '[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":1440,"refundPercentage":100}]';
    current_tiers JSONB;
    next_version BIGINT;
BEGIN
    IF current_database() NOT LIKE 'football_booking_demo_%'
            OR to_regclass('public.booking_demo_environment') IS NULL THEN
        RAISE EXCEPTION 'Seed requires a dedicated football_booking_demo_* database and DEMO marker';
    END IF;
    EXECUTE 'SELECT EXISTS (SELECT 1 FROM public.booking_demo_environment WHERE environment = ''DEMO'')' INTO marker;
    IF NOT marker THEN RAISE EXCEPTION 'DEMO environment marker missing'; END IF;
    PERFORM id FROM stadiums WHERE id = stadium AND owner_id = owner_user FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Explicit stadium/owner pair does not match'; END IF;
    SELECT tiers INTO current_tiers FROM stadium_cancellation_policies
        WHERE stadium_id = stadium ORDER BY version DESC LIMIT 1;
    IF current_tiers = example THEN RETURN; END IF;
    SELECT coalesce(max(version), 0) + 1 INTO next_version
        FROM stadium_cancellation_policies WHERE stadium_id = stadium;
    INSERT INTO stadium_cancellation_policies(stadium_id, version, created_by, created_at, tiers)
        VALUES (stadium, next_version, owner_user, now(), example);
END $$;
