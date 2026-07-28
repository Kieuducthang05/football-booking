CREATE TABLE community_posts (
    id BIGSERIAL PRIMARY KEY,
    author_id BIGINT NOT NULL,
    body TEXT,
    visibility VARCHAR(30) NOT NULL DEFAULT 'MEMBERS_ONLY',
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    shared_post_id BIGINT,
    reaction_count INTEGER NOT NULL DEFAULT 0,
    comment_count INTEGER NOT NULL DEFAULT 0,
    share_count INTEGER NOT NULL DEFAULT 0,
    edited_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_community_posts_author
        FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT fk_community_posts_shared_post
        FOREIGN KEY (shared_post_id) REFERENCES community_posts (id),
    CONSTRAINT ck_community_posts_body_length
        CHECK (body IS NULL OR CHAR_LENGTH(body) <= 5000),
    CONSTRAINT ck_community_posts_visibility
        CHECK (visibility IN ('MEMBERS_ONLY')),
    CONSTRAINT ck_community_posts_status
        CHECK (status IN ('ACTIVE', 'HIDDEN', 'DELETED')),
    CONSTRAINT ck_community_posts_counters
        CHECK (reaction_count >= 0 AND comment_count >= 0 AND share_count >= 0),
    CONSTRAINT ck_community_posts_not_self_shared
        CHECK (shared_post_id IS NULL OR shared_post_id <> id),
    CONSTRAINT ck_community_posts_deleted_at
        CHECK (
            (status = 'DELETED' AND deleted_at IS NOT NULL)
            OR (status <> 'DELETED' AND deleted_at IS NULL)
        )
);

CREATE INDEX idx_community_posts_feed
    ON community_posts (created_at DESC, id DESC)
    WHERE status = 'ACTIVE';
CREATE INDEX idx_community_posts_author
    ON community_posts (author_id, created_at DESC, id DESC);
CREATE INDEX idx_community_posts_shared
    ON community_posts (shared_post_id)
    WHERE shared_post_id IS NOT NULL;

CREATE TABLE community_post_media (
    post_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    position SMALLINT NOT NULL,
    CONSTRAINT pk_community_post_media PRIMARY KEY (post_id, file_id),
    CONSTRAINT uk_community_post_media_position UNIQUE (post_id, position),
    CONSTRAINT fk_community_post_media_post
        FOREIGN KEY (post_id) REFERENCES community_posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_community_post_media_file
        FOREIGN KEY (file_id) REFERENCES stored_files (id),
    CONSTRAINT ck_community_post_media_position CHECK (position BETWEEN 0 AND 9)
);

CREATE INDEX idx_community_post_media_file
    ON community_post_media (file_id);

CREATE TABLE community_post_reactions (
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    type VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_community_post_reactions PRIMARY KEY (post_id, user_id),
    CONSTRAINT fk_community_post_reactions_post
        FOREIGN KEY (post_id) REFERENCES community_posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_community_post_reactions_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_community_post_reactions_type
        CHECK (type IN ('LIKE', 'LOVE', 'HAHA', 'WOW', 'SAD', 'ANGRY'))
);

CREATE INDEX idx_community_post_reactions_user
    ON community_post_reactions (user_id, post_id);

CREATE TABLE community_comments (
    id BIGSERIAL PRIMARY KEY,
    post_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    parent_comment_id BIGINT,
    body VARCHAR(2000) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    reaction_count INTEGER NOT NULL DEFAULT 0,
    reply_count INTEGER NOT NULL DEFAULT 0,
    edited_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_community_comments_post
        FOREIGN KEY (post_id) REFERENCES community_posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_community_comments_author
        FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT fk_community_comments_parent
        FOREIGN KEY (parent_comment_id) REFERENCES community_comments (id),
    CONSTRAINT ck_community_comments_body
        CHECK (BTRIM(body) <> '' AND CHAR_LENGTH(body) <= 2000),
    CONSTRAINT ck_community_comments_status
        CHECK (status IN ('ACTIVE', 'HIDDEN', 'DELETED')),
    CONSTRAINT ck_community_comments_counters
        CHECK (reaction_count >= 0 AND reply_count >= 0),
    CONSTRAINT ck_community_comments_not_self_parent
        CHECK (parent_comment_id IS NULL OR parent_comment_id <> id),
    CONSTRAINT ck_community_comments_deleted_at
        CHECK (
            (status = 'DELETED' AND deleted_at IS NOT NULL)
            OR (status <> 'DELETED' AND deleted_at IS NULL)
        )
);

CREATE INDEX idx_community_comments_post
    ON community_comments (post_id, created_at ASC, id ASC)
    WHERE status = 'ACTIVE';
CREATE INDEX idx_community_comments_parent
    ON community_comments (parent_comment_id, created_at ASC, id ASC)
    WHERE parent_comment_id IS NOT NULL AND status = 'ACTIVE';
CREATE INDEX idx_community_comments_author
    ON community_comments (author_id, created_at DESC, id DESC);
