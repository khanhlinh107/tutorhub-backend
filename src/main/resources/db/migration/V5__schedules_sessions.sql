-- V5: weekly schedules and class sessions (FR07). Design: docs/design/erd.md section 5.

-- One row per weekday. Changing a schedule ends this row and starts a new one.
CREATE TABLE schedules (
    id                    UUID PRIMARY KEY,
    org_id                UUID    NOT NULL,
    class_id              UUID    NOT NULL,
    teacher_membership_id UUID    NOT NULL,
    room_id               UUID,
    day_of_week           INTEGER NOT NULL,
    start_time            TIME    NOT NULL,
    end_time              TIME    NOT NULL,
    effective_from        DATE    NOT NULL,
    effective_to          DATE    NOT NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_schedules_org_id UNIQUE (org_id, id),
    CONSTRAINT fk_schedules_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT fk_schedules_teacher FOREIGN KEY (org_id, teacher_membership_id) REFERENCES memberships (org_id, id),
    CONSTRAINT fk_schedules_room FOREIGN KEY (org_id, room_id) REFERENCES rooms (org_id, id),
    CONSTRAINT ck_schedules_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_schedules_time CHECK (end_time > start_time),
    CONSTRAINT ck_schedules_period CHECK (effective_to >= effective_from - INTERVAL '1' DAY)
);
CREATE INDEX ix_schedules_class ON schedules (org_id, class_id, effective_to);

-- original_date never changes when a session moves: it decides which month's tuition the session belongs to.
CREATE TABLE class_sessions (
    id                    UUID PRIMARY KEY,
    org_id                UUID        NOT NULL,
    class_id              UUID        NOT NULL,
    schedule_id           UUID,
    teacher_membership_id UUID        NOT NULL,
    room_id               UUID,
    original_date         DATE        NOT NULL,
    starts_at             TIMESTAMP WITH TIME ZONE NOT NULL,
    ends_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    status                VARCHAR(20) NOT NULL,
    cancel_reason         VARCHAR(300),
    makeup_of_session_id  UUID,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_class_sessions_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_class_sessions_schedule_date UNIQUE (schedule_id, original_date),
    CONSTRAINT fk_class_sessions_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT fk_class_sessions_schedule FOREIGN KEY (org_id, schedule_id) REFERENCES schedules (org_id, id),
    CONSTRAINT fk_class_sessions_teacher FOREIGN KEY (org_id, teacher_membership_id)
        REFERENCES memberships (org_id, id),
    CONSTRAINT fk_class_sessions_room FOREIGN KEY (org_id, room_id) REFERENCES rooms (org_id, id),
    CONSTRAINT fk_class_sessions_makeup FOREIGN KEY (org_id, makeup_of_session_id)
        REFERENCES class_sessions (org_id, id),
    CONSTRAINT ck_class_sessions_time CHECK (ends_at > starts_at),
    CONSTRAINT ck_class_sessions_status CHECK (status IN ('SCHEDULED', 'HELD', 'CANCELLED')),
    CONSTRAINT ck_class_sessions_makeup CHECK (makeup_of_session_id IS NULL OR schedule_id IS NULL)
);
CREATE INDEX ix_class_sessions_org_start ON class_sessions (org_id, starts_at);
CREATE INDEX ix_class_sessions_class ON class_sessions (org_id, class_id, original_date);
CREATE INDEX ix_class_sessions_teacher ON class_sessions (org_id, teacher_membership_id, starts_at);
CREATE INDEX ix_class_sessions_room ON class_sessions (org_id, room_id, starts_at);
CREATE INDEX ix_class_sessions_makeup ON class_sessions (org_id, makeup_of_session_id);
