ALTER TABLE stadiums
    ALTER COLUMN latitude DROP NOT NULL,
    ALTER COLUMN longitude DROP NOT NULL,
    ADD COLUMN representative_name VARCHAR(100),
    ADD COLUMN contact_email VARCHAR(150),
    ADD COLUMN google_maps_url VARCHAR(2048),
    ADD COLUMN location_note VARCHAR(500),
    ADD COLUMN verification_documents JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN reviewed_by BIGINT,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN rejection_reason VARCHAR(1000),
    ADD COLUMN source_owner_request_id BIGINT;

ALTER TABLE stadiums
    ADD CONSTRAINT fk_stadiums_reviewer
        FOREIGN KEY (reviewed_by) REFERENCES users(id),
    ADD CONSTRAINT fk_stadiums_source_owner_request
        FOREIGN KEY (source_owner_request_id) REFERENCES owner_requests(id) ON DELETE SET NULL,
    ADD CONSTRAINT uk_stadiums_source_owner_request UNIQUE (source_owner_request_id);

ALTER TABLE owner_request_evidences
    ADD COLUMN stadium_id BIGINT,
    ADD CONSTRAINT fk_owner_evidence_stadium
        FOREIGN KEY (stadium_id) REFERENCES stadiums(id) ON DELETE CASCADE;

CREATE INDEX idx_owner_evidence_stadium ON owner_request_evidences(stadium_id);
