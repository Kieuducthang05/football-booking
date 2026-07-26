ALTER TABLE owner_requests
    ADD COLUMN representative_name VARCHAR(100),
    ADD COLUMN contact_email VARCHAR(150),
    ADD COLUMN address_line VARCHAR(255),
    ADD COLUMN ward VARCHAR(100),
    ADD COLUMN district VARCHAR(100),
    ADD COLUMN city VARCHAR(100),
    ADD COLUMN google_maps_url VARCHAR(2048),
    ADD COLUMN location_note VARCHAR(500),
    ADD COLUMN business_description VARCHAR(1000);

CREATE TABLE owner_request_evidences (
    id BIGSERIAL PRIMARY KEY,
    owner_request_id BIGINT,
    uploaded_by BIGINT NOT NULL,
    source_type VARCHAR(10) NOT NULL,
    category VARCHAR(30) NOT NULL,
    title VARCHAR(150),
    original_file_name VARCHAR(255),
    content_type VARCHAR(100),
    file_size BIGINT,
    storage_key VARCHAR(500),
    external_url VARCHAR(2048),
    status VARCHAR(20) NOT NULL DEFAULT 'TEMPORARY',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    attached_at TIMESTAMPTZ,
    CONSTRAINT fk_owner_evidence_request
        FOREIGN KEY (owner_request_id) REFERENCES owner_requests(id) ON DELETE CASCADE,
    CONSTRAINT fk_owner_evidence_uploader
        FOREIGN KEY (uploaded_by) REFERENCES users(id),
    CONSTRAINT ck_owner_evidence_source_type
        CHECK (source_type IN ('FILE', 'LINK')),
    CONSTRAINT ck_owner_evidence_status
        CHECK (status IN ('TEMPORARY', 'ATTACHED', 'DELETED')),
    CONSTRAINT ck_owner_evidence_source
        CHECK (
            (source_type = 'FILE'
                AND storage_key IS NOT NULL
                AND external_url IS NULL
                AND original_file_name IS NOT NULL
                AND content_type IS NOT NULL
                AND file_size IS NOT NULL)
            OR
            (source_type = 'LINK'
                AND external_url IS NOT NULL
                AND storage_key IS NULL)
        )
);

CREATE INDEX idx_owner_evidence_request ON owner_request_evidences(owner_request_id);
CREATE INDEX idx_owner_evidence_uploader_status
    ON owner_request_evidences(uploaded_by, status, created_at);
CREATE UNIQUE INDEX uk_owner_evidence_temporary_file
    ON owner_request_evidences(storage_key)
    WHERE status <> 'DELETED';
