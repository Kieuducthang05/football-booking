ALTER TABLE stored_files ADD COLUMN physical_deleted_at TIMESTAMPTZ;

-- Existing DELETED rows are retried too; deleting an absent UUID file is idempotent.
CREATE INDEX idx_stored_files_pending_physical_deletion
    ON stored_files (updated_at, id)
    WHERE status = 'DELETED' AND physical_deleted_at IS NULL;
