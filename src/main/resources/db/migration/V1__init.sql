-- V1: baseline migration for the base code.
-- The real domain schema (users, organizations, memberships, ...) arrives in V2+ (task T03).
CREATE TABLE app_metadata (
    meta_key   VARCHAR(100) PRIMARY KEY,
    meta_value VARCHAR(255) NOT NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO app_metadata (meta_key, meta_value) VALUES ('schema_baseline', 'v1');
