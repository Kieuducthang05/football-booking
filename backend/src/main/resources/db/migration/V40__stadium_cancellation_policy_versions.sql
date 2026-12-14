-- BD-01. Additive after the pre-existing, uncommitted S2-07 V39.
CREATE TABLE stadium_cancellation_policies (
    id BIGSERIAL PRIMARY KEY,
    stadium_id BIGINT NOT NULL REFERENCES stadiums(id),
    version BIGINT NOT NULL CHECK (version > 0),
    created_by BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL,
    tiers JSONB NOT NULL,
    UNIQUE (stadium_id, version)
);

CREATE FUNCTION guard_stadium_cancellation_policy() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    tier JSONB;
    cutoff BIGINT;
    percentage NUMERIC;
    previous_cutoff BIGINT := -1;
    previous_percentage NUMERIC := -1;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Cancellation policy versions are immutable';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM stadiums WHERE id = NEW.stadium_id AND owner_id = NEW.created_by) THEN
        RAISE EXCEPTION 'Policy author must own the stadium';
    END IF;
    IF jsonb_typeof(NEW.tiers) <> 'array' OR jsonb_array_length(NEW.tiers) NOT BETWEEN 1 AND 100 THEN
        RAISE EXCEPTION 'Invalid policy tiers';
    END IF;
    FOR tier IN SELECT value FROM jsonb_array_elements(NEW.tiers) LOOP
        cutoff := (tier->>'cutoffMinutes')::BIGINT;
        percentage := (tier->>'refundPercentage')::NUMERIC;
        IF cutoff IS NULL OR percentage IS NULL OR cutoff < 0 OR cutoff <= previous_cutoff
                OR (previous_cutoff = -1 AND cutoff <> 0)
                OR percentage NOT BETWEEN 0 AND 100 OR percentage < previous_percentage
                OR percentage <> round(percentage, 2) THEN
            RAISE EXCEPTION 'Invalid cancellation policy cutoff or percentage';
        END IF;
        previous_cutoff := cutoff;
        previous_percentage := percentage;
    END LOOP;
    RETURN NEW;
END $$;

CREATE TRIGGER guard_stadium_cancellation_policy
BEFORE INSERT OR UPDATE OR DELETE ON stadium_cancellation_policies
FOR EACH ROW EXECUTE FUNCTION guard_stadium_cancellation_policy();
