CREATE TABLE admin_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    action VARCHAR(100) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id BIGINT NOT NULL,
    old_value TEXT,
    new_value TEXT,
    reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_admin_audit_logs_action CHECK (BTRIM(action) <> ''),
    CONSTRAINT ck_admin_audit_logs_target_type CHECK (BTRIM(target_type) <> '')
);

CREATE INDEX idx_admin_audit_logs_admin_created_at
    ON admin_audit_logs (admin_id, created_at DESC, id DESC);
CREATE INDEX idx_admin_audit_logs_target
    ON admin_audit_logs (target_type, target_id, created_at DESC, id DESC);

CREATE OR REPLACE FUNCTION reject_admin_audit_log_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'admin_audit_logs are immutable' USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_admin_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON admin_audit_logs
    FOR EACH ROW EXECUTE FUNCTION reject_admin_audit_log_mutation();

CREATE TABLE notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    reference_type VARCHAR(50),
    reference_id BIGINT,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_notifications_type CHECK (BTRIM(type) <> ''),
    CONSTRAINT ck_notifications_title CHECK (BTRIM(title) <> ''),
    CONSTRAINT ck_notifications_message CHECK (BTRIM(message) <> ''),
    CONSTRAINT ck_notifications_reference CHECK (
        (reference_type IS NULL AND reference_id IS NULL)
        OR (reference_type IS NOT NULL AND reference_id IS NOT NULL)
    )
);

CREATE INDEX idx_notifications_user_created_at
    ON notifications (user_id, created_at DESC, id DESC);
CREATE INDEX idx_notifications_user_unread
    ON notifications (user_id, created_at DESC, id DESC)
    WHERE read_at IS NULL;
