CREATE TABLE owner_requests (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    business_name VARCHAR(150) NOT NULL,
    contact_phone VARCHAR(20) NOT NULL,
    verification_documents JSONB NOT NULL,
    status VARCHAR(20) NOT NULL,
    reviewed_by BIGINT,
    reviewed_at TIMESTAMPTZ,
    rejection_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_owner_requests_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_owner_requests_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT ck_owner_requests_business_name CHECK (BTRIM(business_name) <> ''),
    CONSTRAINT ck_owner_requests_contact_phone CHECK (contact_phone ~ '^\+[1-9][0-9]{7,14}$'),
    CONSTRAINT ck_owner_requests_documents CHECK (
        JSONB_TYPEOF(verification_documents) = 'array'
        AND JSONB_ARRAY_LENGTH(verification_documents) BETWEEN 1 AND 10
    ),
    CONSTRAINT ck_owner_requests_status CHECK (
        status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')
    ),
    CONSTRAINT ck_owner_requests_review CHECK (
        (status = 'PENDING'
            AND reviewed_by IS NULL
            AND reviewed_at IS NULL
            AND rejection_reason IS NULL)
        OR (status = 'APPROVED'
            AND reviewed_by IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND rejection_reason IS NULL)
        OR (status = 'REJECTED'
            AND reviewed_by IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND rejection_reason IS NOT NULL
            AND BTRIM(rejection_reason) <> '')
        OR (status = 'CANCELLED'
            AND reviewed_by IS NULL
            AND reviewed_at IS NULL
            AND rejection_reason IS NULL)
    )
);

CREATE UNIQUE INDEX uk_owner_requests_pending_user
    ON owner_requests (user_id)
    WHERE status = 'PENDING';

CREATE INDEX idx_owner_requests_user_created
    ON owner_requests (user_id, created_at DESC);

CREATE INDEX idx_owner_requests_status_created
    ON owner_requests (status, created_at DESC);
