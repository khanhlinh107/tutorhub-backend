-- V6: attendance (FR08). Design: docs/design/erd.md section 5.

-- Counts the saves of a lesson's attendance, so two people cannot overwrite each other unnoticed.
ALTER TABLE class_sessions ADD COLUMN attendance_version INTEGER DEFAULT 0 NOT NULL;

CREATE TABLE attendance (
    id            UUID PRIMARY KEY,
    org_id        UUID        NOT NULL,
    session_id    UUID        NOT NULL,
    enrollment_id UUID        NOT NULL,
    status        VARCHAR(20) NOT NULL,
    late_minutes  INTEGER,
    note          VARCHAR(300),
    recorded_by   UUID        NOT NULL REFERENCES users (id),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_attendance_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_attendance_session_enrollment UNIQUE (session_id, enrollment_id),
    CONSTRAINT fk_attendance_session FOREIGN KEY (org_id, session_id) REFERENCES class_sessions (org_id, id),
    CONSTRAINT fk_attendance_enrollment FOREIGN KEY (org_id, enrollment_id) REFERENCES enrollments (org_id, id),
    CONSTRAINT ck_attendance_status CHECK (status IN ('PRESENT', 'LATE', 'ABSENT_EXCUSED', 'ABSENT_UNEXCUSED')),
    CONSTRAINT ck_attendance_late CHECK (late_minutes IS NULL OR (status = 'LATE' AND late_minutes BETWEEN 1 AND 300))
);
CREATE INDEX ix_attendance_enrollment ON attendance (org_id, enrollment_id);
