ALTER TABLE activities
    ADD COLUMN cancellation_reason VARCHAR(500) NULL,
    ADD COLUMN cancelled_at DATETIME(6) NULL,
    ADD CONSTRAINT ck_activity_cancellation CHECK (
        (status = 'CANCELLED' AND cancellation_reason IS NOT NULL AND cancelled_at IS NOT NULL)
        OR (status <> 'CANCELLED' AND cancellation_reason IS NULL AND cancelled_at IS NULL)
    );
