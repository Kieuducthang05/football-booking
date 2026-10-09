ALTER TABLE password_reset_codes
    ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0
    CHECK (auth_version >= 0);

-- Old codes have no trustworthy issuance version. Require a new code after rollout.
UPDATE password_reset_codes
SET used_at = CURRENT_TIMESTAMP
WHERE used_at IS NULL;

-- Every new code must explicitly capture the account's current security version.
ALTER TABLE password_reset_codes ALTER COLUMN auth_version DROP DEFAULT;
