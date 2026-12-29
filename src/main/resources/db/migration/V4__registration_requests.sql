-- V4: online admissions (FR06). Design: docs/design/erd.md section 4.

ALTER TABLE classes ADD COLUMN enrollment_open BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE classes ADD COLUMN enrollment_info VARCHAR(1000);

-- open_marker is TRUE while a request waits for something and NULL once it is decided, so a family has at most
-- one open request per student and class, and may apply again after a decision.
CREATE TABLE registration_requests (
    id                  UUID PRIMARY KEY,
    org_id              UUID         NOT NULL,
    class_id            UUID         NOT NULL,
    enrollment_id       UUID,
    student_name        VARCHAR(120) NOT NULL,
    student_key         VARCHAR(500) NOT NULL,
    date_of_birth       DATE,
    guardian_name       VARCHAR(120) NOT NULL,
    relationship        VARCHAR(20)  NOT NULL,
    contact_email       VARCHAR(254) NOT NULL,
    contact_phone       VARCHAR(20),
    verify_token_hash   VARCHAR(64)  NOT NULL,
    verify_expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    contact_verified_at TIMESTAMP WITH TIME ZONE,
    status              VARCHAR(20)  NOT NULL,
    open_marker         BOOLEAN,
    decision_note       VARCHAR(500),
    decided_at          TIMESTAMP WITH TIME ZONE,
    decided_by          UUID         REFERENCES users (id),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_registration_requests_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT fk_registration_requests_enrollment FOREIGN KEY (org_id, enrollment_id)
        REFERENCES enrollments (org_id, id),
    CONSTRAINT uq_registration_requests_open UNIQUE (class_id, contact_email, student_key, open_marker),
    CONSTRAINT uq_registration_requests_token UNIQUE (verify_token_hash),
    CONSTRAINT ck_registration_requests_relationship CHECK (relationship IN ('FATHER', 'MOTHER', 'OTHER')),
    CONSTRAINT ck_registration_requests_verified CHECK (status = 'UNVERIFIED' OR contact_verified_at IS NOT NULL),
    CONSTRAINT ck_registration_requests_state CHECK (
        (status IN ('UNVERIFIED', 'PENDING', 'WAITLISTED') AND open_marker IS NOT NULL AND open_marker = TRUE
            AND enrollment_id IS NULL)
        OR (status = 'APPROVED' AND open_marker IS NULL AND enrollment_id IS NOT NULL)
        OR (status = 'REJECTED' AND open_marker IS NULL AND enrollment_id IS NULL))
);
CREATE INDEX ix_registration_requests_org ON registration_requests (org_id, status, contact_verified_at);
