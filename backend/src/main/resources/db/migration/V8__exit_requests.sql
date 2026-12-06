ALTER TABLE registration_attempts
    ADD COLUMN pending_exit_request_id BIGINT NULL,
    ADD UNIQUE KEY uk_attempt_activity_id (activity_id, attempt_id);

CREATE TABLE exit_requests (
    exit_request_id BIGINT NOT NULL AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    attempt_id BIGINT NOT NULL,
    state VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reason VARCHAR(500) NOT NULL,
    version BIGINT NOT NULL DEFAULT 1,
    submitted_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    active_attempt_id BIGINT GENERATED ALWAYS AS (CASE WHEN state='PENDING' THEN attempt_id ELSE NULL END) STORED,
    PRIMARY KEY (exit_request_id),
    UNIQUE KEY uk_exit_attempt_id (attempt_id, exit_request_id),
    UNIQUE KEY uk_exit_pending_attempt (active_attempt_id),
    KEY ix_exit_activity_order (activity_id, submitted_at, exit_request_id),
    CONSTRAINT fk_exit_attempt FOREIGN KEY (activity_id, attempt_id)
        REFERENCES registration_attempts(activity_id, attempt_id),
    CONSTRAINT ck_exit_state CHECK (state IN ('PENDING','WITHDRAWN','APPROVED','REJECTED','CLOSED_ACTIVITY_CANCELLED','CLOSED_PARTICIPATION_ENDED')),
    CONSTRAINT ck_exit_reason CHECK (CHAR_LENGTH(reason) BETWEEN 1 AND 500),
    CONSTRAINT ck_exit_version CHECK (version > 0),
    CONSTRAINT ck_exit_resolution CHECK ((state='PENDING' AND resolved_at IS NULL) OR (state<>'PENDING' AND resolved_at IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE registration_attempts
    ADD CONSTRAINT fk_attempt_pending_exit FOREIGN KEY (attempt_id, pending_exit_request_id)
        REFERENCES exit_requests(attempt_id, exit_request_id);
