CREATE TABLE chat_conversations (
    id BIGSERIAL PRIMARY KEY,
    type VARCHAR(20) NOT NULL DEFAULT 'DIRECT',
    direct_key VARCHAR(100) NOT NULL,
    created_by BIGINT NOT NULL,
    last_message_id BIGINT,
    last_message_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_chat_conversations_direct_key UNIQUE (direct_key),
    CONSTRAINT fk_chat_conversations_created_by
        FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_chat_conversations_type CHECK (type IN ('DIRECT')),
    CONSTRAINT ck_chat_conversations_direct_key CHECK (BTRIM(direct_key) <> '')
);

CREATE INDEX idx_chat_conversations_last_message
    ON chat_conversations (last_message_at DESC NULLS LAST, id DESC);

CREATE TABLE chat_conversation_members (
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_read_message_id BIGINT,
    last_read_at TIMESTAMPTZ,
    unread_count INTEGER NOT NULL DEFAULT 0,
    muted_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_chat_conversation_members PRIMARY KEY (conversation_id, user_id),
    CONSTRAINT fk_chat_members_conversation
        FOREIGN KEY (conversation_id) REFERENCES chat_conversations (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_members_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_chat_members_unread_count CHECK (unread_count >= 0)
);

CREATE INDEX idx_chat_members_user
    ON chat_conversation_members (user_id, conversation_id)
    WHERE deleted_at IS NULL;

CREATE TABLE chat_messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    client_message_id UUID NOT NULL,
    type VARCHAR(20) NOT NULL,
    content VARCHAR(4000),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    edited_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_chat_messages_sender_client UNIQUE (sender_id, client_message_id),
    CONSTRAINT fk_chat_messages_conversation
        FOREIGN KEY (conversation_id) REFERENCES chat_conversations (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_messages_sender
        FOREIGN KEY (sender_id) REFERENCES users (id),
    CONSTRAINT ck_chat_messages_type
        CHECK (type IN ('TEXT', 'IMAGE', 'FILE', 'MIXED', 'SYSTEM')),
    CONSTRAINT ck_chat_messages_status
        CHECK (status IN ('ACTIVE', 'DELETED_FOR_EVERYONE')),
    CONSTRAINT ck_chat_messages_content
        CHECK (content IS NULL OR (BTRIM(content) <> '' AND CHAR_LENGTH(content) <= 4000)),
    CONSTRAINT ck_chat_messages_deleted_at
        CHECK (
            (status = 'DELETED_FOR_EVERYONE' AND deleted_at IS NOT NULL)
            OR (status = 'ACTIVE' AND deleted_at IS NULL)
        )
);

CREATE INDEX idx_chat_messages_conversation
    ON chat_messages (conversation_id, created_at DESC, id DESC);

CREATE TABLE chat_message_attachments (
    message_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    position SMALLINT NOT NULL,
    CONSTRAINT pk_chat_message_attachments PRIMARY KEY (message_id, file_id),
    CONSTRAINT uk_chat_message_attachments_position UNIQUE (message_id, position),
    CONSTRAINT fk_chat_attachments_message
        FOREIGN KEY (message_id) REFERENCES chat_messages (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_attachments_file
        FOREIGN KEY (file_id) REFERENCES stored_files (id),
    CONSTRAINT ck_chat_attachments_position CHECK (position BETWEEN 0 AND 4)
);

CREATE INDEX idx_chat_attachments_file
    ON chat_message_attachments (file_id);

ALTER TABLE chat_conversations
    ADD CONSTRAINT fk_chat_conversations_last_message
    FOREIGN KEY (last_message_id) REFERENCES chat_messages (id);

ALTER TABLE chat_conversation_members
    ADD CONSTRAINT fk_chat_members_last_read_message
    FOREIGN KEY (last_read_message_id) REFERENCES chat_messages (id);
