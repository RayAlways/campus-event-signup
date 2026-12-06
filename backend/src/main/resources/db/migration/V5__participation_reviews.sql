ALTER TABLE registration_attempts
    ADD COLUMN participation_reviewed_by BIGINT NULL,
    ADD COLUMN participation_reviewed_at DATETIME(6) NULL,
    ADD COLUMN participation_review_reason VARCHAR(500) CHARACTER SET utf8mb4 NULL,
    ADD CONSTRAINT fk_attempt_reviewer FOREIGN KEY (participation_reviewed_by) REFERENCES users(user_id);
