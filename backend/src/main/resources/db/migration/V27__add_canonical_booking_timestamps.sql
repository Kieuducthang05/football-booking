-- S1-00B expand phase. Canonical booking instants are derived only from the
-- locked Asia/Ho_Chi_Minh interpretation of complete, valid historical local
-- ranges. Rows without deterministic evidence remain readable and explicitly
-- LEGACY_UNKNOWN. Existing local columns remain for compatibility/rollback.
ALTER TABLE bookings
    ADD COLUMN start_at TIMESTAMPTZ,
    ADD COLUMN end_at TIMESTAMPTZ,
    ADD COLUMN expires_at TIMESTAMPTZ,
    ADD COLUMN completed_at TIMESTAMPTZ,
    ADD COLUMN cancelled_at TIMESTAMPTZ,
    ADD COLUMN temporal_snapshot_provenance VARCHAR(30)
        NOT NULL DEFAULT 'LEGACY_UNKNOWN',
    ADD COLUMN temporal_snapshot_derivation_rule VARCHAR(120),
    ADD COLUMN temporal_snapshot_derivation_version INTEGER;

-- Install shape guards while every historical row is still in the safe
-- LEGACY_UNKNOWN default shape. The backfill below must pass these guards.
-- Doing this before data updates also avoids pending FK trigger events blocking
-- ALTER TABLE on populated upgrade databases.
ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_temporal_snapshot_provenance CHECK (
        temporal_snapshot_provenance IN (
            'NATIVE', 'LEGACY_EXACT', 'LEGACY_DERIVED_EXACT', 'LEGACY_UNKNOWN'
        )
    ),
    ADD CONSTRAINT ck_bookings_temporal_snapshot_shape CHECK (
        (
            temporal_snapshot_provenance = 'LEGACY_UNKNOWN'
            AND start_at IS NULL
            AND end_at IS NULL
            AND expires_at IS NULL
            AND temporal_snapshot_derivation_rule IS NULL
            AND temporal_snapshot_derivation_version IS NULL
        )
        OR
        (
            temporal_snapshot_provenance <> 'LEGACY_UNKNOWN'
            AND start_at IS NOT NULL
            AND end_at IS NOT NULL
            AND start_at < end_at
            AND (
                expires_at IS NULL
                OR expires_at = created_at + INTERVAL '10 minutes'
            )
            AND (
                (
                    temporal_snapshot_provenance = 'LEGACY_DERIVED_EXACT'
                    AND BTRIM(temporal_snapshot_derivation_rule) <> ''
                    AND temporal_snapshot_derivation_version > 0
                )
                OR
                (
                    temporal_snapshot_provenance <> 'LEGACY_DERIVED_EXACT'
                    AND temporal_snapshot_derivation_rule IS NULL
                    AND temporal_snapshot_derivation_version IS NULL
                )
            )
        )
    );

CREATE INDEX idx_bookings_field_start_end
    ON bookings (field_id, start_at, end_at)
    WHERE start_at IS NOT NULL AND end_at IS NOT NULL;

UPDATE bookings
SET start_at = (booking_date + start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh',
    end_at = (booking_date + end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh',
    temporal_snapshot_provenance = 'LEGACY_DERIVED_EXACT',
    temporal_snapshot_derivation_rule =
        'BOOKING_LOCAL_DATE_TIME_ASIA_HO_CHI_MINH_V1',
    temporal_snapshot_derivation_version = 1
WHERE booking_date IS NOT NULL
  AND start_time IS NOT NULL
  AND end_time IS NOT NULL
  AND start_time < end_time
  -- PostgreSQL otherwise resolves an overlap by choosing one offset. These are
  -- every overlap interval in the Asia/Ho_Chi_Minh rules through its final 1975
  -- transition; either endpoint inside one is intentionally non-authoritative.
  AND NOT ((booking_date + start_time) >= TIMESTAMP '1911-04-30 23:53:30'
      AND (booking_date + start_time) < TIMESTAMP '1911-05-01 00:00:00')
  AND NOT ((booking_date + end_time) >= TIMESTAMP '1911-04-30 23:53:30'
      AND (booking_date + end_time) < TIMESTAMP '1911-05-01 00:00:00')
  AND NOT ((booking_date + start_time) >= TIMESTAMP '1945-09-01 22:00:00'
      AND (booking_date + start_time) < TIMESTAMP '1945-09-02 00:00:00')
  AND NOT ((booking_date + end_time) >= TIMESTAMP '1945-09-01 22:00:00'
      AND (booking_date + end_time) < TIMESTAMP '1945-09-02 00:00:00')
  AND NOT ((booking_date + start_time) >= TIMESTAMP '1955-07-01 00:00:00'
      AND (booking_date + start_time) < TIMESTAMP '1955-07-01 01:00:00')
  AND NOT ((booking_date + end_time) >= TIMESTAMP '1955-07-01 00:00:00'
      AND (booking_date + end_time) < TIMESTAMP '1955-07-01 01:00:00')
  AND NOT ((booking_date + start_time) >= TIMESTAMP '1975-06-12 23:00:00'
      AND (booking_date + start_time) < TIMESTAMP '1975-06-13 00:00:00')
  AND NOT ((booking_date + end_time) >= TIMESTAMP '1975-06-12 23:00:00'
      AND (booking_date + end_time) < TIMESTAMP '1975-06-13 00:00:00')
  AND ((booking_date + start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh')
      < ((booking_date + end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh')
  AND (((booking_date + start_time) AT TIME ZONE 'Asia/Ho_Chi_Minh')
      AT TIME ZONE 'Asia/Ho_Chi_Minh') = booking_date + start_time
  AND (((booking_date + end_time) AT TIME ZONE 'Asia/Ho_Chi_Minh')
      AT TIME ZONE 'Asia/Ho_Chi_Minh') = booking_date + end_time;

-- A legacy online hold has exact expiry evidence only after its canonical
-- interval was derived successfully. Keep unresolved temporal rows fail closed
-- instead of attaching a partial authoritative snapshot to LEGACY_UNKNOWN.
UPDATE bookings
SET expires_at = created_at + INTERVAL '10 minutes'
WHERE status = 'PENDING_PAYMENT'
  AND temporal_snapshot_provenance <> 'LEGACY_UNKNOWN';

-- Status history is the only existing evidence of the actual transition
-- instant. Do not substitute end_at or updated_at when no event exists.
UPDATE bookings booking
SET completed_at = history.transitioned_at
FROM (
    SELECT booking_id, MIN(created_at) AS transitioned_at
    FROM booking_status_history
    WHERE new_status = 'COMPLETED'
    GROUP BY booking_id
) history
WHERE booking.id = history.booking_id;

UPDATE bookings booking
SET cancelled_at = history.transitioned_at
FROM (
    SELECT booking_id, MIN(created_at) AS transitioned_at
    FROM booking_status_history
    WHERE new_status = 'CANCELLED'
    GROUP BY booking_id
) history
WHERE booking.id = history.booking_id;
