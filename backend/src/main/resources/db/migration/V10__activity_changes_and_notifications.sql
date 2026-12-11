CREATE TABLE activity_changes (
    change_id BIGINT NOT NULL AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    config_version BIGINT NOT NULL,
    change_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reason VARCHAR(500) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    before_data JSON NOT NULL,
    after_data JSON NOT NULL,
    PRIMARY KEY (change_id),
    UNIQUE KEY uk_change_activity_version (activity_id, config_version),
    KEY ix_change_history (activity_id, occurred_at, change_id),
    CONSTRAINT fk_change_activity FOREIGN KEY (activity_id) REFERENCES activities(activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notifications (
    notification_id BIGINT NOT NULL AUTO_INCREMENT,
    change_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    read_at DATETIME(6) NULL,
    PRIMARY KEY (notification_id),
    UNIQUE KEY uk_notification_change_recipient (change_id, recipient_id),
    KEY ix_notification_recipient (recipient_id),
    CONSTRAINT fk_notification_change FOREIGN KEY (change_id) REFERENCES activity_changes(change_id),
    CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id) REFERENCES users(user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
