CREATE TABLE activities (
    activity_id BIGINT NOT NULL AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'DRAFT',
    title VARCHAR(100) NULL,
    description TEXT NULL,
    location VARCHAR(200) NULL,
    capacity INT NULL,
    enrollment_mode VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    exit_policy VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    registration_opens_at DATETIME(6) NULL,
    registration_closes_at DATETIME(6) NULL,
    starts_at DATETIME(6) NULL,
    ends_at DATETIME(6) NULL,
    config_version BIGINT NOT NULL DEFAULT 1,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (activity_id),
    KEY ix_activities_owner_status (owner_id, status, updated_at, activity_id),
    CONSTRAINT fk_activity_owner FOREIGN KEY (owner_id) REFERENCES users(user_id),
    CONSTRAINT ck_activity_capacity CHECK (capacity IS NULL OR capacity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE command_receipts (
    actor_id BIGINT NOT NULL,
    command_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_digest CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    target_id BIGINT NOT NULL,
    http_status SMALLINT NOT NULL,
    response_data JSON NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (actor_id, command_key),
    CONSTRAINT fk_receipt_actor FOREIGN KEY (actor_id) REFERENCES users(user_id),
    CONSTRAINT fk_receipt_activity FOREIGN KEY (target_id) REFERENCES activities(activity_id)
) ENGINE=InnoDB;
