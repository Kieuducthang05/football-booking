ALTER TABLE stored_files DROP CONSTRAINT ck_stored_files_purpose;
ALTER TABLE stored_files
    ADD CONSTRAINT ck_stored_files_purpose CHECK (
        purpose IN (
            'STADIUM_APPLICATION_EVIDENCE',
            'POST_MEDIA',
            'CHAT_ATTACHMENT',
            'AVATAR',
            'STADIUM_COVER_IMAGE',
            'STADIUM_DIAGRAM'
        )
    );

ALTER TABLE stadiums
    ADD COLUMN diagram_image_file_id BIGINT,
    ADD CONSTRAINT fk_stadiums_diagram_image
        FOREIGN KEY (diagram_image_file_id) REFERENCES stored_files (id),
    ADD CONSTRAINT uk_stadiums_diagram_image UNIQUE (diagram_image_file_id);

CREATE INDEX idx_stadiums_diagram_image_file_id
    ON stadiums (diagram_image_file_id)
    WHERE diagram_image_file_id IS NOT NULL;
