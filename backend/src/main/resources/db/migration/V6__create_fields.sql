CREATE TABLE fields (
    id BIGSERIAL PRIMARY KEY,
    stadium_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    field_type VARCHAR(30) NOT NULL,
    surface_type VARCHAR(100),
    capacity INTEGER,
    description VARCHAR(2000),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_fields_stadium FOREIGN KEY (stadium_id) REFERENCES stadiums (id),
    CONSTRAINT uk_fields_stadium_name UNIQUE (stadium_id, name),
    CONSTRAINT ck_fields_name CHECK (BTRIM(name) <> ''),
    CONSTRAINT ck_fields_field_type CHECK (
        field_type IN ('FIVE_A_SIDE', 'SEVEN_A_SIDE', 'ELEVEN_A_SIDE')
    ),
    CONSTRAINT ck_fields_surface_type CHECK (surface_type IS NULL OR BTRIM(surface_type) <> ''),
    CONSTRAINT ck_fields_capacity CHECK (capacity IS NULL OR capacity > 0),
    CONSTRAINT ck_fields_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_fields_stadium_id ON fields (stadium_id);
CREATE INDEX idx_fields_status ON fields (status);
CREATE UNIQUE INDEX ux_fields_stadium_name_ci
    ON fields (stadium_id, LOWER(BTRIM(name)));
