ALTER TABLE owner_requests RENAME TO stadium_applications;
ALTER SEQUENCE owner_requests_id_seq RENAME TO stadium_applications_id_seq;

ALTER TABLE stadium_applications
    RENAME CONSTRAINT fk_owner_requests_user TO fk_stadium_applications_user;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT fk_owner_requests_reviewer TO fk_stadium_applications_reviewer;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT ck_owner_requests_business_name TO ck_stadium_applications_business_name;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT ck_owner_requests_contact_phone TO ck_stadium_applications_contact_phone;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT ck_owner_requests_documents TO ck_stadium_applications_documents;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT ck_owner_requests_status TO ck_stadium_applications_status;
ALTER TABLE stadium_applications
    RENAME CONSTRAINT ck_owner_requests_review TO ck_stadium_applications_review;

ALTER INDEX uk_owner_requests_pending_user RENAME TO uk_stadium_applications_pending_user;
ALTER INDEX idx_owner_requests_user_created RENAME TO idx_stadium_applications_user_created;
ALTER INDEX idx_owner_requests_status_created RENAME TO idx_stadium_applications_status_created;

ALTER TABLE owner_request_evidences RENAME TO stadium_application_evidences;
ALTER SEQUENCE owner_request_evidences_id_seq RENAME TO stadium_application_evidences_id_seq;
ALTER TABLE stadium_application_evidences RENAME COLUMN owner_request_id TO application_id;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT fk_owner_evidence_request TO fk_stadium_application_evidence_application;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT fk_owner_evidence_uploader TO fk_stadium_application_evidence_uploader;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT fk_owner_evidence_stadium TO fk_stadium_application_evidence_stadium;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT ck_owner_evidence_source_type TO ck_stadium_application_evidence_source_type;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT ck_owner_evidence_status TO ck_stadium_application_evidence_status;
ALTER TABLE stadium_application_evidences
    RENAME CONSTRAINT ck_owner_evidence_source TO ck_stadium_application_evidence_source;

ALTER INDEX idx_owner_evidence_request RENAME TO idx_stadium_application_evidence_application;
ALTER INDEX idx_owner_evidence_uploader_status RENAME TO idx_stadium_application_evidence_uploader_status;
ALTER INDEX uk_owner_evidence_temporary_file RENAME TO uk_stadium_application_evidence_temporary_file;
ALTER INDEX idx_owner_evidence_stadium RENAME TO idx_stadium_application_evidence_stadium;

ALTER TABLE stadiums RENAME COLUMN source_owner_request_id TO source_application_id;
ALTER TABLE stadiums
    RENAME CONSTRAINT fk_stadiums_source_owner_request TO fk_stadiums_source_application;
ALTER TABLE stadiums
    RENAME CONSTRAINT uk_stadiums_source_owner_request TO uk_stadiums_source_application;

ALTER TABLE stored_files DROP CONSTRAINT ck_stored_files_purpose;
UPDATE stored_files
SET purpose = 'STADIUM_APPLICATION_EVIDENCE'
WHERE purpose = 'OWNER_EVIDENCE';
ALTER TABLE stored_files
    ADD CONSTRAINT ck_stored_files_purpose CHECK (
        purpose IN ('STADIUM_APPLICATION_EVIDENCE', 'POST_MEDIA', 'CHAT_ATTACHMENT', 'AVATAR')
    );

UPDATE notifications
SET type = CASE type
    WHEN 'OWNER_REQUEST_SUBMITTED' THEN 'STADIUM_APPLICATION_SUBMITTED'
    WHEN 'OWNER_REQUEST_APPROVED' THEN 'STADIUM_APPLICATION_APPROVED'
    WHEN 'OWNER_REQUEST_REJECTED' THEN 'STADIUM_APPLICATION_REJECTED'
    ELSE type
END
WHERE type IN ('OWNER_REQUEST_SUBMITTED', 'OWNER_REQUEST_APPROVED', 'OWNER_REQUEST_REJECTED');

UPDATE notifications
SET reference_type = 'STADIUM_APPLICATION'
WHERE reference_type = 'OWNER_REQUEST';

-- Audit rows are intentionally immutable. Existing rows keep their historical
-- OWNER_REQUEST labels; all newly written rows use STADIUM_APPLICATION.

-- Legacy Stadium rows are preserved without changing DRAFT, PENDING_APPROVAL,
-- or REJECTED. They remain available for lookup but are read-only workflow
-- history: the old Stadium moderation endpoints are removed, and a new
-- location must be submitted through StadiumApplication.
