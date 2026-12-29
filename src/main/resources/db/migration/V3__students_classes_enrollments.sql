-- V3: students, guardians, classes, teacher assignments and enrollments (FR04, FR05).
-- Design: docs/design/erd.md section 4.
-- active_marker is TRUE for the current row and NULL for history, so each unique constraint below allows
-- any number of past rows but only one current row.

CREATE TABLE students (
    id            UUID PRIMARY KEY,
    org_id        UUID         NOT NULL REFERENCES organizations (id),
    user_id       UUID         REFERENCES users (id),
    code          VARCHAR(30)  NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    date_of_birth DATE,
    search_text   VARCHAR(500) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_students_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_students_org_code UNIQUE (org_id, code),
    CONSTRAINT uq_students_org_user UNIQUE (org_id, user_id),
    CONSTRAINT ck_students_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);
CREATE INDEX ix_students_org_status ON students (org_id, status, full_name);

CREATE TABLE guardians (
    id          UUID PRIMARY KEY,
    org_id      UUID         NOT NULL REFERENCES organizations (id),
    user_id     UUID         REFERENCES users (id),
    full_name   VARCHAR(120) NOT NULL,
    email       VARCHAR(254),
    phone       VARCHAR(20),
    search_text VARCHAR(1000) NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_guardians_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_guardians_org_email UNIQUE (org_id, email),
    CONSTRAINT uq_guardians_org_user UNIQUE (org_id, user_id),
    CONSTRAINT ck_guardians_contact CHECK (email IS NOT NULL OR phone IS NOT NULL),
    CONSTRAINT ck_guardians_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);

CREATE TABLE student_guardians (
    id            UUID PRIMARY KEY,
    org_id        UUID        NOT NULL,
    student_id    UUID        NOT NULL,
    guardian_id   UUID        NOT NULL,
    relationship  VARCHAR(20) NOT NULL,
    confirmed_at  TIMESTAMP WITH TIME ZONE,
    ended_at      TIMESTAMP WITH TIME ZONE,
    active_marker BOOLEAN,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_student_guardians_student FOREIGN KEY (org_id, student_id) REFERENCES students (org_id, id),
    CONSTRAINT fk_student_guardians_guardian FOREIGN KEY (org_id, guardian_id) REFERENCES guardians (org_id, id),
    CONSTRAINT uq_student_guardians_active UNIQUE (student_id, guardian_id, active_marker),
    CONSTRAINT ck_student_guardians_relationship CHECK (relationship IN ('FATHER', 'MOTHER', 'OTHER')),
    CONSTRAINT ck_student_guardians_marker CHECK ((active_marker = TRUE AND ended_at IS NULL)
        OR (active_marker IS NULL AND ended_at IS NOT NULL))
);
CREATE INDEX ix_student_guardians_guardian ON student_guardians (org_id, guardian_id);

CREATE TABLE classes (
    id         UUID PRIMARY KEY,
    org_id     UUID         NOT NULL REFERENCES organizations (id),
    name       VARCHAR(120) NOT NULL,
    subject    VARCHAR(80)  NOT NULL,
    capacity   INTEGER      NOT NULL,
    status     VARCHAR(20)  NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_classes_org_id UNIQUE (org_id, id),
    CONSTRAINT ck_classes_capacity CHECK (capacity > 0),
    CONSTRAINT ck_classes_status CHECK (status IN ('DRAFT', 'ACTIVE', 'CLOSED'))
);
CREATE INDEX ix_classes_org_status ON classes (org_id, status);

CREATE TABLE class_teachers (
    id            UUID PRIMARY KEY,
    org_id        UUID NOT NULL,
    class_id      UUID NOT NULL,
    membership_id UUID NOT NULL,
    start_date    DATE NOT NULL,
    end_date      DATE,
    active_marker BOOLEAN,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_class_teachers_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT fk_class_teachers_membership FOREIGN KEY (org_id, membership_id) REFERENCES memberships (org_id, id),
    CONSTRAINT uq_class_teachers_active UNIQUE (class_id, membership_id, active_marker),
    CONSTRAINT ck_class_teachers_marker CHECK ((active_marker = TRUE AND end_date IS NULL)
        OR (active_marker IS NULL AND end_date IS NOT NULL))
);
CREATE INDEX ix_class_teachers_membership ON class_teachers (org_id, membership_id);

-- Both dates are inclusive. An enrollment cancelled before its first day ends one day before it starts,
-- so it covers no session at all.
CREATE TABLE enrollments (
    id            UUID PRIMARY KEY,
    org_id        UUID        NOT NULL,
    class_id      UUID        NOT NULL,
    student_id    UUID        NOT NULL,
    start_date    DATE        NOT NULL,
    end_date      DATE,
    status        VARCHAR(20) NOT NULL,
    active_marker BOOLEAN,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_enrollments_org_id UNIQUE (org_id, id),
    CONSTRAINT fk_enrollments_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT fk_enrollments_student FOREIGN KEY (org_id, student_id) REFERENCES students (org_id, id),
    CONSTRAINT uq_enrollments_active UNIQUE (class_id, student_id, active_marker),
    CONSTRAINT ck_enrollments_state CHECK (
        (status = 'ACTIVE' AND active_marker IS NOT NULL AND active_marker = TRUE AND end_date IS NULL)
        OR (status = 'WITHDRAWN' AND active_marker IS NULL AND end_date IS NOT NULL)),
    CONSTRAINT ck_enrollments_period CHECK (end_date IS NULL OR end_date >= start_date - INTERVAL '1' DAY)
);
CREATE INDEX ix_enrollments_class ON enrollments (org_id, class_id, status);
CREATE INDEX ix_enrollments_student ON enrollments (org_id, student_id);

-- An invitation for a parent or a student names the profile that the new account will open.
ALTER TABLE invitations ADD COLUMN student_id UUID;
ALTER TABLE invitations ADD COLUMN guardian_id UUID;
ALTER TABLE invitations ADD CONSTRAINT fk_invitations_student
    FOREIGN KEY (org_id, student_id) REFERENCES students (org_id, id);
ALTER TABLE invitations ADD CONSTRAINT fk_invitations_guardian
    FOREIGN KEY (org_id, guardian_id) REFERENCES guardians (org_id, id);
ALTER TABLE invitations ADD CONSTRAINT ck_invitations_target CHECK (
    (role = 'TEACHER' AND student_id IS NULL AND guardian_id IS NULL)
    OR (role = 'STUDENT' AND student_id IS NOT NULL AND guardian_id IS NULL)
    OR (role = 'PARENT' AND guardian_id IS NOT NULL AND student_id IS NULL));
