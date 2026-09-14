-- S1-00A expand phase. Existing booking totals are immutable historical facts.
-- Copy only exact whole-VND totals; never consult mutable field prices or a
-- current cancellation policy. Rows that cannot satisfy the target money
-- representation remain readable through legacy columns and fail closed.
ALTER TABLE bookings
    ADD COLUMN booking_price_amount NUMERIC(19, 0),
    ADD COLUMN gross_amount NUMERIC(19, 0),
    ADD COLUMN snapshot_currency VARCHAR(3),
    ADD COLUMN financial_snapshot_provenance VARCHAR(30)
        NOT NULL DEFAULT 'LEGACY_UNKNOWN',
    ADD COLUMN financial_snapshot_derivation_rule VARCHAR(120),
    ADD COLUMN financial_snapshot_derivation_version INTEGER,
    ADD COLUMN cancellation_policy_snapshot_provenance VARCHAR(30)
        NOT NULL DEFAULT 'LEGACY_UNKNOWN',
    ADD COLUMN cancellation_policy_snapshot_derivation_rule VARCHAR(120),
    ADD COLUMN cancellation_policy_snapshot_derivation_version INTEGER,
    ADD COLUMN cancellation_policy_snapshot_schema_version INTEGER,
    ADD COLUMN cancellation_policy_id BIGINT,
    ADD COLUMN cancellation_policy_version BIGINT;

UPDATE bookings
SET booking_price_amount = total_price,
    gross_amount = total_price,
    snapshot_currency = 'VND',
    financial_snapshot_provenance = 'LEGACY_EXACT'
WHERE total_price = TRUNC(total_price)
  AND total_price >= 0;

ALTER TABLE bookings
    ADD CONSTRAINT ck_bookings_financial_snapshot_provenance CHECK (
        financial_snapshot_provenance IN (
            'NATIVE', 'LEGACY_EXACT', 'LEGACY_DERIVED_EXACT', 'LEGACY_UNKNOWN'
        )
    ),
    ADD CONSTRAINT ck_bookings_policy_snapshot_provenance CHECK (
        cancellation_policy_snapshot_provenance IN (
            'NATIVE', 'LEGACY_EXACT', 'LEGACY_DERIVED_EXACT', 'LEGACY_UNKNOWN'
        )
    ),
    ADD CONSTRAINT ck_bookings_financial_snapshot_shape CHECK (
        (
            financial_snapshot_provenance = 'LEGACY_UNKNOWN'
            AND booking_price_amount IS NULL
            AND gross_amount IS NULL
            AND snapshot_currency IS NULL
            AND financial_snapshot_derivation_rule IS NULL
            AND financial_snapshot_derivation_version IS NULL
        )
        OR
        (
            financial_snapshot_provenance <> 'LEGACY_UNKNOWN'
            AND booking_price_amount IS NOT NULL
            AND gross_amount IS NOT NULL
            AND booking_price_amount >= 0
            AND gross_amount >= 0
            AND gross_amount = booking_price_amount
            AND snapshot_currency = 'VND'
            AND (
                (
                    financial_snapshot_provenance = 'LEGACY_DERIVED_EXACT'
                    AND BTRIM(financial_snapshot_derivation_rule) <> ''
                    AND financial_snapshot_derivation_version > 0
                )
                OR
                (
                    financial_snapshot_provenance <> 'LEGACY_DERIVED_EXACT'
                    AND financial_snapshot_derivation_rule IS NULL
                    AND financial_snapshot_derivation_version IS NULL
                )
            )
        )
    ),
    ADD CONSTRAINT ck_bookings_policy_snapshot_shape CHECK (
        (
            cancellation_policy_snapshot_provenance = 'LEGACY_UNKNOWN'
            AND cancellation_policy_snapshot_derivation_rule IS NULL
            AND cancellation_policy_snapshot_derivation_version IS NULL
            AND cancellation_policy_snapshot_schema_version IS NULL
            AND cancellation_policy_id IS NULL
            AND cancellation_policy_version IS NULL
        )
        OR
        (
            cancellation_policy_snapshot_provenance <> 'LEGACY_UNKNOWN'
            AND cancellation_policy_snapshot_schema_version > 0
            AND (
                (
                    cancellation_policy_snapshot_provenance = 'LEGACY_DERIVED_EXACT'
                    AND BTRIM(cancellation_policy_snapshot_derivation_rule) <> ''
                    AND cancellation_policy_snapshot_derivation_version > 0
                )
                OR
                (
                    cancellation_policy_snapshot_provenance <> 'LEGACY_DERIVED_EXACT'
                    AND cancellation_policy_snapshot_derivation_rule IS NULL
                    AND cancellation_policy_snapshot_derivation_version IS NULL
                )
            )
        )
    );

CREATE TABLE booking_cancellation_policy_snapshot_tiers (
    booking_id BIGINT NOT NULL,
    tier_order INTEGER NOT NULL,
    cutoff_minutes BIGINT NOT NULL,
    refund_percentage NUMERIC(5, 2) NOT NULL,
    PRIMARY KEY (booking_id, tier_order),
    CONSTRAINT fk_booking_policy_snapshot_tiers_booking
        FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE CASCADE,
    CONSTRAINT uk_booking_policy_snapshot_tiers_cutoff
        UNIQUE (booking_id, cutoff_minutes),
    CONSTRAINT ck_booking_policy_snapshot_tiers_order CHECK (tier_order >= 0),
    CONSTRAINT ck_booking_policy_snapshot_tiers_cutoff CHECK (cutoff_minutes >= 0),
    CONSTRAINT ck_booking_policy_snapshot_tiers_percentage CHECK (
        refund_percentage BETWEEN 0 AND 100
    )
);

CREATE FUNCTION prevent_booking_snapshot_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF ROW(
        OLD.booking_price_amount,
        OLD.gross_amount,
        OLD.snapshot_currency,
        OLD.financial_snapshot_provenance,
        OLD.financial_snapshot_derivation_rule,
        OLD.financial_snapshot_derivation_version,
        OLD.cancellation_policy_snapshot_provenance,
        OLD.cancellation_policy_snapshot_derivation_rule,
        OLD.cancellation_policy_snapshot_derivation_version,
        OLD.cancellation_policy_snapshot_schema_version,
        OLD.cancellation_policy_id,
        OLD.cancellation_policy_version
    ) IS DISTINCT FROM ROW(
        NEW.booking_price_amount,
        NEW.gross_amount,
        NEW.snapshot_currency,
        NEW.financial_snapshot_provenance,
        NEW.financial_snapshot_derivation_rule,
        NEW.financial_snapshot_derivation_version,
        NEW.cancellation_policy_snapshot_provenance,
        NEW.cancellation_policy_snapshot_derivation_rule,
        NEW.cancellation_policy_snapshot_derivation_version,
        NEW.cancellation_policy_snapshot_schema_version,
        NEW.cancellation_policy_id,
        NEW.cancellation_policy_version
    ) THEN
        RAISE EXCEPTION 'booking snapshot columns are immutable'
            USING ERRCODE = '23514', CONSTRAINT = 'ck_bookings_snapshot_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_bookings_snapshot_immutable
BEFORE UPDATE OF
    booking_price_amount,
    gross_amount,
    snapshot_currency,
    financial_snapshot_provenance,
    financial_snapshot_derivation_rule,
    financial_snapshot_derivation_version,
    cancellation_policy_snapshot_provenance,
    cancellation_policy_snapshot_derivation_rule,
    cancellation_policy_snapshot_derivation_version,
    cancellation_policy_snapshot_schema_version,
    cancellation_policy_id,
    cancellation_policy_version
ON bookings
FOR EACH ROW
EXECUTE FUNCTION prevent_booking_snapshot_update();

CREATE FUNCTION prevent_booking_policy_tier_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'booking cancellation-policy snapshot tiers are immutable'
        USING ERRCODE = '23514', CONSTRAINT = 'ck_booking_policy_snapshot_tiers_immutable';
END;
$$;

CREATE TRIGGER trg_booking_policy_snapshot_tiers_immutable
BEFORE UPDATE ON booking_cancellation_policy_snapshot_tiers
FOR EACH ROW
EXECUTE FUNCTION prevent_booking_policy_tier_update();

CREATE FUNCTION validate_booking_policy_snapshot_completeness()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    checked_booking_id BIGINT;
    checked_provenance VARCHAR(30);
    tier_count BIGINT;
BEGIN
    IF TG_TABLE_NAME = 'bookings' THEN
        checked_booking_id := NEW.id;
    ELSE
        checked_booking_id := COALESCE(NEW.booking_id, OLD.booking_id);
    END IF;

    SELECT cancellation_policy_snapshot_provenance
    INTO checked_provenance
    FROM bookings
    WHERE id = checked_booking_id;

    IF NOT FOUND THEN
        RETURN NULL;
    END IF;

    SELECT COUNT(*)
    INTO tier_count
    FROM booking_cancellation_policy_snapshot_tiers
    WHERE booking_id = checked_booking_id;

    IF checked_provenance = 'LEGACY_UNKNOWN' AND tier_count <> 0 THEN
        RAISE EXCEPTION 'unknown cancellation-policy snapshot cannot contain tiers'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_booking_policy_snapshot_completeness';
    END IF;
    IF checked_provenance <> 'LEGACY_UNKNOWN' AND tier_count = 0 THEN
        RAISE EXCEPTION 'authoritative cancellation-policy snapshot requires tiers'
            USING ERRCODE = '23514',
                  CONSTRAINT = 'ck_booking_policy_snapshot_completeness';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_booking_policy_snapshot_complete_from_booking
AFTER INSERT OR UPDATE ON bookings
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION validate_booking_policy_snapshot_completeness();

CREATE CONSTRAINT TRIGGER trg_booking_policy_snapshot_complete_from_tier
AFTER INSERT OR DELETE OR UPDATE ON booking_cancellation_policy_snapshot_tiers
DEFERRABLE INITIALLY DEFERRED
FOR EACH ROW
EXECUTE FUNCTION validate_booking_policy_snapshot_completeness();
