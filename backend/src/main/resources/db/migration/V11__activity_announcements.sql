ALTER TABLE activities
    ADD COLUMN announcement_body TEXT NULL,
    ADD COLUMN announcement_version BIGINT NULL,
    ADD COLUMN announcement_published_at DATETIME(6) NULL,
    ADD CONSTRAINT ck_activity_announcement CHECK (
        (announcement_body IS NULL AND announcement_version IS NULL AND announcement_published_at IS NULL)
        OR
        (announcement_body IS NOT NULL AND announcement_version IS NOT NULL
            AND announcement_version > 0 AND announcement_published_at IS NOT NULL)
    );
