ALTER TABLE users
    ALTER COLUMN password_hash DROP NOT NULL,
    ADD COLUMN google_subject VARCHAR(255) UNIQUE,
    ADD CONSTRAINT users_google_subject_not_blank CHECK (btrim(google_subject) <> ''),
    ADD CONSTRAINT users_has_credentials CHECK (password_hash IS NOT NULL OR google_subject IS NOT NULL);
