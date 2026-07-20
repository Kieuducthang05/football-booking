CREATE TABLE stadiums (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(2000),
    address VARCHAR(255) NOT NULL,
    ward VARCHAR(100),
    district VARCHAR(100) NOT NULL,
    city VARCHAR(100) NOT NULL,
    latitude NUMERIC(9, 6) NOT NULL,
    longitude NUMERIC(10, 7) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_stadiums_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT ck_stadiums_name CHECK (BTRIM(name) <> ''),
    CONSTRAINT ck_stadiums_address CHECK (BTRIM(address) <> ''),
    CONSTRAINT ck_stadiums_district CHECK (BTRIM(district) <> ''),
    CONSTRAINT ck_stadiums_city CHECK (BTRIM(city) <> ''),
    CONSTRAINT ck_stadiums_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_stadiums_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT ck_stadiums_phone CHECK (phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_stadiums_status CHECK (
        status IN ('DRAFT', 'PENDING_APPROVAL', 'ACTIVE', 'INACTIVE', 'REJECTED')
    )
);

CREATE INDEX idx_stadiums_owner_id ON stadiums (owner_id);
CREATE INDEX idx_stadiums_city_district_status ON stadiums (city, district, status);
CREATE INDEX idx_stadiums_status ON stadiums (status);
