-- Kept in a transaction after V27 so populated upgrades have committed all
-- backfill FK trigger events before PostgreSQL alters the bookings trigger set.
CREATE FUNCTION prevent_booking_temporal_rewrite()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF ROW(
        OLD.start_at,
        OLD.end_at,
        OLD.expires_at,
        OLD.temporal_snapshot_provenance,
        OLD.temporal_snapshot_derivation_rule,
        OLD.temporal_snapshot_derivation_version
    ) IS DISTINCT FROM ROW(
        NEW.start_at,
        NEW.end_at,
        NEW.expires_at,
        NEW.temporal_snapshot_provenance,
        NEW.temporal_snapshot_derivation_rule,
        NEW.temporal_snapshot_derivation_version
    ) THEN
        RAISE EXCEPTION 'booking canonical temporal snapshot is immutable'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_bookings_temporal_snapshot_immutable';
    END IF;
    IF OLD.completed_at IS NOT NULL
            AND NEW.completed_at IS DISTINCT FROM OLD.completed_at THEN
        RAISE EXCEPTION 'booking completed_at is immutable once recorded'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_bookings_completed_at_immutable';
    END IF;
    IF OLD.cancelled_at IS NOT NULL
            AND NEW.cancelled_at IS DISTINCT FROM OLD.cancelled_at THEN
        RAISE EXCEPTION 'booking cancelled_at is immutable once recorded'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_bookings_cancelled_at_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_bookings_temporal_immutable
BEFORE UPDATE OF
    start_at,
    end_at,
    expires_at,
    temporal_snapshot_provenance,
    temporal_snapshot_derivation_rule,
    temporal_snapshot_derivation_version,
    completed_at,
    cancelled_at
ON bookings
FOR EACH ROW
EXECUTE FUNCTION prevent_booking_temporal_rewrite();
