-- S1-06 / DEC-011: durable customer-scoped identity for online booking create.
-- Legacy bookings remain readable with NULL/NULL command metadata.
ALTER TABLE bookings
    ADD COLUMN create_command_key UUID,
    ADD COLUMN create_command_fingerprint VARCHAR(64),
    ADD CONSTRAINT ck_bookings_create_command_identity_pair
        CHECK ((create_command_key IS NULL) = (create_command_fingerprint IS NULL)),
    ADD CONSTRAINT ck_bookings_create_command_fingerprint_sha256
        CHECK (create_command_fingerprint IS NULL
            OR create_command_fingerprint ~ '^[0-9a-f]{64}$');

CREATE UNIQUE INDEX ux_bookings_customer_create_command_key
    ON bookings (customer_id, create_command_key)
    WHERE create_command_key IS NOT NULL;
