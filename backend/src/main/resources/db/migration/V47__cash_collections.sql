CREATE TABLE cash_collections (
    booking_id bigint PRIMARY KEY REFERENCES bookings(id),
    payment_id bigint NOT NULL UNIQUE REFERENCES payments(id),
    actor_id bigint NOT NULL REFERENCES users(id),
    command_key varchar(80) NOT NULL CHECK (btrim(command_key) <> ''),
    reason varchar(500) NOT NULL CHECK (btrim(reason) <> ''),
    reference varchar(100) NOT NULL CHECK (btrim(reference) <> ''),
    amount numeric(14,2) NOT NULL CHECK (amount >= 0 AND amount = trunc(amount)),
    currency varchar(3) NOT NULL DEFAULT 'VND' CHECK (currency = 'VND'),
    paid_at timestamptz NOT NULL
);

CREATE FUNCTION reject_cash_collection_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Cash collection evidence is immutable';
END $$;

CREATE TRIGGER cash_collections_immutable BEFORE UPDATE OR DELETE ON cash_collections
    FOR EACH ROW EXECUTE FUNCTION reject_cash_collection_mutation();
