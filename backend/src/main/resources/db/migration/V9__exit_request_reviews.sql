ALTER TABLE exit_requests
    ADD COLUMN reviewer_id BIGINT NULL,
    ADD COLUMN reviewed_at DATETIME(6) NULL,
    ADD CONSTRAINT fk_exit_reviewer FOREIGN KEY (reviewer_id) REFERENCES users(user_id),
    ADD CONSTRAINT ck_exit_review_pair CHECK ((reviewer_id IS NULL AND reviewed_at IS NULL) OR (reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL));
