-- V8: bank transfers reported by a payment gateway and matching them with invoices (FR12).
-- Design: docs/design/erd.md section 6.

-- A connection to an outside service. The test gateway needs no secret here: its key is derived from the server's
-- secret and this id. A real gateway will need a column for its encrypted key.
CREATE TABLE integrations (
    id         UUID PRIMARY KEY,
    org_id     UUID        NOT NULL REFERENCES organizations (id),
    type       VARCHAR(20) NOT NULL,
    provider   VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_integrations_type UNIQUE (org_id, type),
    CONSTRAINT ck_integrations_type CHECK (type IN ('PAYMENT'))
);

-- Money that arrived in the bank account. The unique key makes a repeated notification harmless.
-- invoice_id is the invoice named in the transfer; which invoices really got the money is in payments.
CREATE TABLE payment_events (
    id                UUID PRIMARY KEY,
    org_id            UUID           NOT NULL REFERENCES organizations (id),
    provider          VARCHAR(20)    NOT NULL,
    provider_event_id VARCHAR(100)   NOT NULL,
    amount            NUMERIC(12, 0) NOT NULL,
    content           VARCHAR(500)   NOT NULL,
    occurred_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    invoice_id        UUID,
    status            VARCHAR(20)    NOT NULL,
    rejected_at       TIMESTAMP WITH TIME ZONE,
    rejected_by       UUID REFERENCES users (id),
    reject_reason     VARCHAR(300),
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_payment_events_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_payment_events_provider UNIQUE (org_id, provider, provider_event_id),
    CONSTRAINT fk_payment_events_invoice FOREIGN KEY (org_id, invoice_id) REFERENCES invoices (org_id, id),
    CONSTRAINT ck_payment_events_amount CHECK (amount > 0),
    CONSTRAINT ck_payment_events_state CHECK (
        (status IN ('PENDING', 'MATCHED') AND rejected_at IS NULL AND reject_reason IS NULL)
        OR (status = 'REJECTED' AND rejected_at IS NOT NULL AND reject_reason IS NOT NULL))
);
CREATE INDEX ix_payment_events_status ON payment_events (org_id, status, occurred_at);

-- A payment made from a bank transfer; one transfer may pay several invoices. Nobody recorded it when it was matched
-- automatically.
ALTER TABLE payments ADD COLUMN event_id UUID;
ALTER TABLE payments ADD CONSTRAINT fk_payments_event FOREIGN KEY (org_id, event_id)
    REFERENCES payment_events (org_id, id);
ALTER TABLE payments ALTER COLUMN recorded_by DROP NOT NULL;
ALTER TABLE payments ADD CONSTRAINT ck_payments_recorded CHECK (recorded_by IS NOT NULL OR event_id IS NOT NULL);
CREATE INDEX ix_payments_event ON payments (org_id, event_id);
CREATE INDEX ix_payments_paid_on ON payments (org_id, paid_on);

-- What the system does on its own has no actor.
ALTER TABLE audit_events ALTER COLUMN actor_user_id DROP NOT NULL;

-- The bank of the test gateway: transfers made up on the payments page. No money moves.
CREATE TABLE sandbox_transfers (
    id          UUID PRIMARY KEY,
    org_id      UUID           NOT NULL REFERENCES organizations (id),
    amount      NUMERIC(12, 0) NOT NULL,
    content     VARCHAR(500)   NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT ck_sandbox_transfers_amount CHECK (amount > 0)
);
CREATE INDEX ix_sandbox_transfers_org ON sandbox_transfers (org_id, created_at);
