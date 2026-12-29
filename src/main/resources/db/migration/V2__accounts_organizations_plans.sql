-- V2: accounts, organizations, memberships, rooms, audit log and subscription plans (FR01-FR03, FR23, FR26).
-- Design: docs/design/erd.md section 3 and docs/design/plans.md section 5.

CREATE TABLE organizations (
    id                UUID PRIMARY KEY,
    name              VARCHAR(120) NOT NULL,
    slug              VARCHAR(80)  NOT NULL,
    model             VARCHAR(20)  NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    bank_bin          VARCHAR(6),
    bank_account_no   VARCHAR(19),
    bank_account_name VARCHAR(120),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_organizations_slug UNIQUE (slug),
    CONSTRAINT ck_organizations_model CHECK (model IN ('SMALL_CLASS', 'CENTER')),
    CONSTRAINT ck_organizations_status CHECK (status IN ('ACTIVE', 'LOCKED'))
);

CREATE TABLE users (
    id                UUID PRIMARY KEY,
    email             VARCHAR(254) NOT NULL,
    password_hash     VARCHAR(100) NOT NULL,
    full_name         VARCHAR(120) NOT NULL,
    email_verified_at TIMESTAMP WITH TIME ZONE,
    platform_role     VARCHAR(20),
    status            VARCHAR(20)  NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_platform_role CHECK (platform_role IN ('SUPER_ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('PENDING', 'ACTIVE', 'LOCKED'))
);

CREATE TABLE memberships (
    id         UUID PRIMARY KEY,
    org_id     UUID        NOT NULL REFERENCES organizations (id),
    user_id    UUID        NOT NULL REFERENCES users (id),
    role       VARCHAR(20) NOT NULL,
    status     VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_memberships_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_memberships_org_user_role UNIQUE (org_id, user_id, role),
    CONSTRAINT ck_memberships_role CHECK (role IN ('OWNER', 'TEACHER', 'PARENT', 'STUDENT')),
    CONSTRAINT ck_memberships_status CHECK (status IN ('ACTIVE', 'LOCKED'))
);
CREATE INDEX ix_memberships_user ON memberships (user_id, status);

CREATE TABLE invitations (
    id          UUID PRIMARY KEY,
    org_id      UUID         NOT NULL REFERENCES organizations (id),
    email       VARCHAR(254) NOT NULL,
    role        VARCHAR(20)  NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at TIMESTAMP WITH TIME ZONE,
    revoked_at  TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_invitations_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_invitations_token UNIQUE (token_hash),
    CONSTRAINT ck_invitations_role CHECK (role IN ('TEACHER', 'PARENT', 'STUDENT'))
);
CREATE INDEX ix_invitations_org_email ON invitations (org_id, email);

CREATE TABLE rooms (
    id         UUID PRIMARY KEY,
    org_id     UUID         NOT NULL REFERENCES organizations (id),
    name       VARCHAR(80)  NOT NULL,
    capacity   INTEGER      NOT NULL,
    status     VARCHAR(20)  NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_rooms_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_rooms_org_name UNIQUE (org_id, name),
    CONSTRAINT ck_rooms_capacity CHECK (capacity > 0),
    CONSTRAINT ck_rooms_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);

CREATE TABLE refresh_tokens (
    id            UUID PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES users (id),
    membership_id UUID        REFERENCES memberships (id),
    family_id     UUID        NOT NULL,
    token_hash    VARCHAR(64) NOT NULL,
    expires_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    rotated_at    TIMESTAMP WITH TIME ZONE,
    revoked_at    TIMESTAMP WITH TIME ZONE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX ix_refresh_tokens_family ON refresh_tokens (family_id);

CREATE TABLE auth_tokens (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id),
    purpose    VARCHAR(20) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_auth_tokens_hash UNIQUE (token_hash),
    CONSTRAINT ck_auth_tokens_purpose CHECK (purpose IN ('VERIFY_EMAIL', 'RESET_PASSWORD'))
);
CREATE INDEX ix_auth_tokens_user ON auth_tokens (user_id, purpose);

CREATE TABLE audit_events (
    id            UUID PRIMARY KEY,
    org_id        UUID REFERENCES organizations (id),
    actor_user_id UUID         NOT NULL REFERENCES users (id),
    action        VARCHAR(60)  NOT NULL,
    entity_type   VARCHAR(60)  NOT NULL,
    entity_id     UUID         NOT NULL,
    before_data   VARCHAR(4000),
    after_data    VARCHAR(4000),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_audit_events_org ON audit_events (org_id, created_at);

CREATE TABLE plans (
    code          VARCHAR(20) PRIMARY KEY,
    name          VARCHAR(40)    NOT NULL,
    monthly_price DECIMAL(15, 0) NOT NULL,
    max_classes   INTEGER,
    max_students  INTEGER
);
INSERT INTO plans (code, name, monthly_price, max_classes, max_students) VALUES
    ('FREE', 'Free', 0, 2, 60),
    ('PREMIUM', 'Premium', 99000, NULL, NULL),
    ('BUSINESS', 'Business', 299000, NULL, NULL);

-- active_marker is TRUE for the running subscription and NULL otherwise, so the unique constraint
-- allows any number of past rows but only one running row per organization.
CREATE TABLE subscriptions (
    id                UUID PRIMARY KEY,
    org_id            UUID           NOT NULL REFERENCES organizations (id),
    plan_code         VARCHAR(20)    NOT NULL REFERENCES plans (code),
    price_at_purchase DECIMAL(15, 0) NOT NULL,
    starts_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    ends_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    active_marker     BOOLEAN,
    activated_by      UUID           NOT NULL REFERENCES users (id),
    note              VARCHAR(255),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_subscriptions_active UNIQUE (org_id, active_marker),
    CONSTRAINT ck_subscriptions_marker CHECK (active_marker IS NULL OR active_marker = TRUE),
    CONSTRAINT ck_subscriptions_plan CHECK (plan_code IN ('PREMIUM', 'BUSINESS')),
    CONSTRAINT ck_subscriptions_period CHECK (ends_at > starts_at)
);
