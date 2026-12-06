ALTER TABLE activities ADD COLUMN registration_closed_at DATETIME(6) NULL;

CREATE TABLE participation_slots (
    slot_id BIGINT NOT NULL AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    current_attempt_id BIGINT NULL,
    PRIMARY KEY (slot_id),
    CONSTRAINT uk_slot_activity_user UNIQUE (activity_id, user_id),
    CONSTRAINT uk_slot_activity_id UNIQUE (activity_id, slot_id),
    CONSTRAINT fk_slot_activity FOREIGN KEY (activity_id) REFERENCES activities(activity_id),
    CONSTRAINT fk_slot_user FOREIGN KEY (user_id) REFERENCES users(user_id)
) ENGINE=InnoDB;

CREATE TABLE registration_attempts (
    attempt_id BIGINT NOT NULL AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    slot_id BIGINT NOT NULL,
    state VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    submitted_at DATETIME(6) NOT NULL,
    application_seq BIGINT NOT NULL,
    version BIGINT NOT NULL DEFAULT 1,
    PRIMARY KEY (attempt_id),
    CONSTRAINT uk_attempt_activity_seq UNIQUE (activity_id, application_seq),
    CONSTRAINT uk_attempt_slot_id UNIQUE (slot_id, attempt_id),
    KEY ix_attempt_activity_state (activity_id, state),
    CONSTRAINT fk_attempt_slot FOREIGN KEY (activity_id, slot_id) REFERENCES participation_slots(activity_id, slot_id),
    CONSTRAINT ck_attempt_state CHECK (state IN ('PENDING','WAITLISTED','CONFIRMED','REJECTED','WITHDRAWN','EXITED','CLOSED_ACTIVITY_CANCELLED')),
    CONSTRAINT ck_attempt_seq CHECK (application_seq > 0),
    CONSTRAINT ck_attempt_version CHECK (version > 0)
) ENGINE=InnoDB;

ALTER TABLE participation_slots ADD CONSTRAINT fk_slot_current_attempt
    FOREIGN KEY (slot_id, current_attempt_id) REFERENCES registration_attempts(slot_id, attempt_id);
