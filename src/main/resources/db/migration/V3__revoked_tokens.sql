-- IDs (jti) of access tokens revoked by logout. The token itself is never stored.
CREATE TABLE revoked_tokens (
    jti VARCHAR(36) PRIMARY KEY,
    expires_at TIMESTAMPTZ NOT NULL
);
