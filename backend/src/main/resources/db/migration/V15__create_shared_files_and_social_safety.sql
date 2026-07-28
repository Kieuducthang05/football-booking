CREATE TABLE stored_files (
    id BIGSERIAL PRIMARY KEY,
    uploaded_by BIGINT NOT NULL,
    purpose VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'TEMPORARY',
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ,
    attached_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_stored_files_uploader
        FOREIGN KEY (uploaded_by) REFERENCES users (id),
    CONSTRAINT uk_stored_files_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_stored_files_purpose
        CHECK (purpose IN ('OWNER_EVIDENCE', 'POST_MEDIA', 'CHAT_ATTACHMENT', 'AVATAR')),
    CONSTRAINT ck_stored_files_status
        CHECK (status IN ('TEMPORARY', 'ATTACHED', 'DELETED')),
    CONSTRAINT ck_stored_files_size
        CHECK (file_size BETWEEN 1 AND 5242880),
    CONSTRAINT ck_stored_files_checksum
        CHECK (checksum_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_stored_files_temporary_expiry
        CHECK (status <> 'TEMPORARY' OR expires_at IS NOT NULL),
    CONSTRAINT ck_stored_files_attached_at
        CHECK (status <> 'ATTACHED' OR attached_at IS NOT NULL),
    CONSTRAINT ck_stored_files_deleted_at
        CHECK (status <> 'DELETED' OR deleted_at IS NOT NULL)
);

CREATE INDEX idx_stored_files_uploader_status
    ON stored_files (uploaded_by, status, created_at DESC, id DESC);
CREATE INDEX idx_stored_files_temporary_expiry
    ON stored_files (expires_at, id)
    WHERE status = 'TEMPORARY';

CREATE TABLE user_blocks (
    blocker_id BIGINT NOT NULL,
    blocked_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_user_blocks PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT fk_user_blocks_blocker
        FOREIGN KEY (blocker_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_blocks_blocked
        FOREIGN KEY (blocked_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_blocks_not_self CHECK (blocker_id <> blocked_id)
);

CREATE INDEX idx_user_blocks_blocked
    ON user_blocks (blocked_id, blocker_id);
CREATE INDEX idx_user_blocks_blocker_created
    ON user_blocks (blocker_id, created_at DESC, blocked_id DESC);

CREATE TABLE content_reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_id BIGINT NOT NULL,
    reason VARCHAR(30) NOT NULL,
    description VARCHAR(1000),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reviewed_by BIGINT,
    resolution VARCHAR(1000),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_content_reports_reporter
        FOREIGN KEY (reporter_id) REFERENCES users (id),
    CONSTRAINT fk_content_reports_reviewer
        FOREIGN KEY (reviewed_by) REFERENCES users (id),
    CONSTRAINT ck_content_reports_target_type
        CHECK (target_type IN ('POST', 'COMMENT', 'MESSAGE', 'USER')),
    CONSTRAINT ck_content_reports_target_id CHECK (target_id > 0),
    CONSTRAINT ck_content_reports_reason
        CHECK (reason IN ('SPAM', 'HARASSMENT', 'SCAM', 'INAPPROPRIATE', 'OTHER')),
    CONSTRAINT ck_content_reports_status
        CHECK (status IN ('PENDING', 'REVIEWING', 'RESOLVED', 'REJECTED')),
    CONSTRAINT ck_content_reports_final_resolution CHECK (
        status NOT IN ('RESOLVED', 'REJECTED')
        OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
            AND resolution IS NOT NULL AND BTRIM(resolution) <> '')
    )
);

CREATE UNIQUE INDEX uk_content_reports_pending
    ON content_reports (reporter_id, target_type, target_id)
    WHERE status = 'PENDING';
CREATE INDEX idx_content_reports_status_created
    ON content_reports (status, created_at DESC, id DESC);
CREATE INDEX idx_content_reports_target
    ON content_reports (target_type, target_id, created_at DESC, id DESC);
CREATE INDEX idx_content_reports_reporter
    ON content_reports (reporter_id, created_at DESC, id DESC);
