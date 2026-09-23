ALTER TABLE booking_status_history
    ALTER COLUMN old_status DROP NOT NULL,
    ALTER COLUMN changed_by DROP NOT NULL,
    ADD COLUMN actor_type VARCHAR(20),
    ADD COLUMN transition_source VARCHAR(50),
    ADD COLUMN correlation_id VARCHAR(128);

ALTER TABLE booking_status_history
    ADD CONSTRAINT ck_booking_status_history_actor_type
        CHECK (actor_type IS NULL OR actor_type IN ('CUSTOMER', 'OWNER', 'SYSTEM', 'ADMIN')),
    ADD CONSTRAINT ck_booking_status_history_source
        CHECK (transition_source IS NULL OR transition_source IN (
            'ONLINE_BOOKING_CREATE',
            'OWNER_OFFLINE_BOOKING_CREATE',
            'CUSTOMER_CANCEL',
            'OWNER_CANCEL',
            'VERIFIED_PAYMENT_CALLBACK',
            'PAYMENT_EXPIRATION',
            'SYSTEM_COMPLETION',
            'OWNER_OFFLINE_COMPLETION'
        )),
    ADD CONSTRAINT ck_booking_status_history_actor_identity
        CHECK (
            actor_type IS NOT NULL
            AND (
                (actor_type = 'SYSTEM' AND changed_by IS NULL)
            OR (actor_type IN ('CUSTOMER', 'OWNER', 'ADMIN') AND changed_by IS NOT NULL)
            )
        ) NOT VALID,
    ADD CONSTRAINT ck_booking_status_history_new_audit_complete
        CHECK (
            transition_source IS NOT NULL
            AND correlation_id IS NOT NULL
            AND BTRIM(correlation_id) <> ''
            AND reason IS NOT NULL
            AND BTRIM(reason) <> ''
        ) NOT VALID;

CREATE INDEX ix_booking_status_history_correlation
    ON booking_status_history (correlation_id)
    WHERE correlation_id IS NOT NULL;

COMMENT ON COLUMN booking_status_history.actor_type IS
    'Legacy rows before V36 remain null; NOT VALID checks require all new rows to identify CUSTOMER/OWNER/SYSTEM/ADMIN.';
COMMENT ON COLUMN booking_status_history.transition_source IS
    'Trusted backend trigger. Null only for legacy rows created before V36.';
COMMENT ON COLUMN booking_status_history.correlation_id IS
    'Stable command/provider/scheduler correlation. Null only for legacy rows created before V36.';
