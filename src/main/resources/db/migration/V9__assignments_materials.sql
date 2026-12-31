-- V9: assignments, submissions, class materials and their files (FR15-FR17). Design: docs/design/erd.md section 7.

CREATE TABLE assignments (
    id             UUID PRIMARY KEY,
    org_id         UUID         NOT NULL,
    class_id       UUID         NOT NULL,
    title          VARCHAR(200) NOT NULL,
    description    VARCHAR(5000),
    due_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    max_score      INTEGER      NOT NULL,
    allow_resubmit BOOLEAN      NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_assignments_org_id UNIQUE (org_id, id),
    CONSTRAINT fk_assignments_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT ck_assignments_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED')),
    CONSTRAINT ck_assignments_max_score CHECK (max_score BETWEEN 1 AND 100)
);
CREATE INDEX ix_assignments_class ON assignments (org_id, class_id, status);

-- One row per student and assignment. Handing in again replaces the work and counts attempt_no up.
CREATE TABLE submissions (
    id                 UUID PRIMARY KEY,
    org_id             UUID NOT NULL,
    assignment_id      UUID NOT NULL,
    enrollment_id      UUID NOT NULL,
    attempt_no         INTEGER NOT NULL,
    content            VARCHAR(10000),
    submitted_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    score              NUMERIC(5, 2),
    feedback           VARCHAR(2000),
    graded_at          TIMESTAMP WITH TIME ZONE,
    graded_by          UUID REFERENCES users (id),
    grade_published_at TIMESTAMP WITH TIME ZONE,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_submissions_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_submissions_enrollment UNIQUE (assignment_id, enrollment_id),
    CONSTRAINT fk_submissions_assignment FOREIGN KEY (org_id, assignment_id) REFERENCES assignments (org_id, id),
    CONSTRAINT fk_submissions_enrollment FOREIGN KEY (org_id, enrollment_id) REFERENCES enrollments (org_id, id),
    CONSTRAINT ck_submissions_attempt CHECK (attempt_no >= 1),
    CONSTRAINT ck_submissions_grade CHECK (
        (score IS NULL AND feedback IS NULL AND graded_at IS NULL AND graded_by IS NULL AND grade_published_at IS NULL)
        OR (score >= 0 AND graded_at IS NOT NULL AND graded_by IS NOT NULL))
);
CREATE INDEX ix_submissions_enrollment ON submissions (org_id, enrollment_id);

CREATE TABLE materials (
    id          UUID PRIMARY KEY,
    org_id      UUID          NOT NULL,
    class_id    UUID          NOT NULL,
    title       VARCHAR(200)  NOT NULL,
    description VARCHAR(500),
    search_text VARCHAR(1000) NOT NULL,
    added_by    UUID          NOT NULL REFERENCES users (id),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_materials_org_id UNIQUE (org_id, id),
    CONSTRAINT fk_materials_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id)
);
CREATE INDEX ix_materials_class ON materials (org_id, class_id, created_at);

-- A file belongs to one assignment, submission or material. Until then only the person who uploaded it can open it.
CREATE TABLE files (
    id            UUID PRIMARY KEY,
    org_id        UUID         NOT NULL REFERENCES organizations (id),
    storage_key   VARCHAR(36)  NOT NULL,
    name          VARCHAR(200) NOT NULL,
    type          VARCHAR(20)  NOT NULL,
    size_bytes    INTEGER      NOT NULL,
    uploaded_by   UUID         NOT NULL REFERENCES users (id),
    assignment_id UUID,
    submission_id UUID,
    material_id   UUID,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_files_storage_key UNIQUE (storage_key),
    CONSTRAINT uq_files_material UNIQUE (material_id),
    CONSTRAINT fk_files_assignment FOREIGN KEY (org_id, assignment_id) REFERENCES assignments (org_id, id),
    CONSTRAINT fk_files_submission FOREIGN KEY (org_id, submission_id) REFERENCES submissions (org_id, id),
    CONSTRAINT fk_files_material FOREIGN KEY (org_id, material_id) REFERENCES materials (org_id, id),
    CONSTRAINT ck_files_owner CHECK (
        (assignment_id IS NULL AND submission_id IS NULL) OR (assignment_id IS NULL AND material_id IS NULL)
        OR (submission_id IS NULL AND material_id IS NULL))
);
CREATE INDEX ix_files_assignment ON files (assignment_id);
CREATE INDEX ix_files_submission ON files (submission_id);
CREATE INDEX ix_files_uploader ON files (uploaded_by, created_at);

-- Only used with APP_FILES_STORE=database, for hosts without a lasting disk.
CREATE TABLE file_contents (
    storage_key VARCHAR(36) PRIMARY KEY,
    content     BYTEA NOT NULL
);
