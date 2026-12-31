-- V7: fee policies, invoices and payments (FR09-FR11). Design: docs/design/tuition.md, docs/design/erd.md section 6.
-- Amounts are whole VND.

-- A discount belongs to the enrollment and applies to every invoice issued from now on.
ALTER TABLE enrollments ADD COLUMN discount_type VARCHAR(20) DEFAULT 'NONE' NOT NULL;
ALTER TABLE enrollments ADD COLUMN discount_value NUMERIC(12, 0) DEFAULT 0 NOT NULL;
ALTER TABLE enrollments ADD CONSTRAINT ck_enrollments_discount CHECK (
    (discount_type = 'NONE' AND discount_value = 0)
    OR (discount_type = 'PERCENT' AND discount_value BETWEEN 1 AND 100)
    OR (discount_type = 'AMOUNT' AND discount_value > 0));

-- The price of a class from one month on, until the next row takes over.
CREATE TABLE fee_policies (
    id                   UUID PRIMARY KEY,
    org_id               UUID           NOT NULL,
    class_id             UUID           NOT NULL,
    fee_type             VARCHAR(20)    NOT NULL,
    unit_price           NUMERIC(12, 0) NOT NULL,
    excused_absence_rule VARCHAR(20)    NOT NULL,
    effective_from       DATE           NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_fee_policies_class_from UNIQUE (class_id, effective_from),
    CONSTRAINT fk_fee_policies_class FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id),
    CONSTRAINT ck_fee_policies_type CHECK (fee_type IN ('MONTHLY', 'PER_SESSION')),
    CONSTRAINT ck_fee_policies_rule CHECK (excused_absence_rule IN ('DEDUCT', 'CHARGE')),
    CONSTRAINT ck_fee_policies_price CHECK (unit_price > 0),
    CONSTRAINT ck_fee_policies_from CHECK (EXTRACT(DAY FROM effective_from) = 1)
);
CREATE INDEX ix_fee_policies_org ON fee_policies (org_id, class_id);

-- An invoice copies the price, the discount and the lessons it was calculated from, so no later change reaches it.
-- live_marker is TRUE for the draft or issued invoice and NULL for cancelled ones: one live invoice per month.
CREATE TABLE invoices (
    id                   UUID PRIMARY KEY,
    org_id               UUID           NOT NULL,
    enrollment_id        UUID           NOT NULL,
    code                 VARCHAR(20)    NOT NULL,
    period_start         DATE           NOT NULL,
    due_date             DATE           NOT NULL,
    fee_type             VARCHAR(20)    NOT NULL,
    unit_price           NUMERIC(12, 0) NOT NULL,
    excused_absence_rule VARCHAR(20)    NOT NULL,
    lesson_count         INTEGER        NOT NULL,
    charged_count        INTEGER        NOT NULL,
    lessons              VARCHAR(20000) NOT NULL,
    discount_type        VARCHAR(20)    NOT NULL,
    discount_value       NUMERIC(12, 0) NOT NULL,
    tuition_amount       NUMERIC(12, 0) NOT NULL,
    discount_amount      NUMERIC(12, 0) NOT NULL,
    total_amount         NUMERIC(12, 0) NOT NULL,
    status               VARCHAR(20)    NOT NULL,
    live_marker          BOOLEAN,
    issued_at            TIMESTAMP WITH TIME ZONE,
    issued_by            UUID REFERENCES users (id),
    cancelled_at         TIMESTAMP WITH TIME ZONE,
    cancelled_by         UUID REFERENCES users (id),
    cancel_reason        VARCHAR(300),
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_invoices_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_invoices_code UNIQUE (org_id, code),
    CONSTRAINT uq_invoices_live UNIQUE (enrollment_id, period_start, live_marker),
    CONSTRAINT fk_invoices_enrollment FOREIGN KEY (org_id, enrollment_id) REFERENCES enrollments (org_id, id),
    CONSTRAINT ck_invoices_period CHECK (EXTRACT(DAY FROM period_start) = 1),
    CONSTRAINT ck_invoices_lessons CHECK (charged_count >= 0 AND charged_count <= lesson_count),
    CONSTRAINT ck_invoices_amounts CHECK (total_amount >= 0 AND discount_amount >= 0
        AND discount_amount <= tuition_amount),
    CONSTRAINT ck_invoices_state CHECK (
        (status = 'DRAFT' AND live_marker IS NOT NULL AND live_marker = TRUE AND issued_at IS NULL)
        OR (status = 'ISSUED' AND live_marker IS NOT NULL AND live_marker = TRUE AND issued_at IS NOT NULL
            AND cancelled_at IS NULL)
        OR (status = 'CANCELLED' AND live_marker IS NULL AND issued_at IS NOT NULL AND cancelled_at IS NOT NULL
            AND cancel_reason IS NOT NULL))
);
CREATE INDEX ix_invoices_org_period ON invoices (org_id, period_start);
CREATE INDEX ix_invoices_enrollment ON invoices (org_id, enrollment_id);

-- What a later invoice adds or deducts because an earlier month changed after it had been issued.
CREATE TABLE invoice_adjustments (
    id                 UUID PRIMARY KEY,
    org_id             UUID           NOT NULL,
    invoice_id         UUID           NOT NULL,
    adjusts_invoice_id UUID           NOT NULL,
    amount             NUMERIC(12, 0) NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_invoice_adjustments UNIQUE (invoice_id, adjusts_invoice_id),
    CONSTRAINT fk_invoice_adjustments_invoice FOREIGN KEY (org_id, invoice_id) REFERENCES invoices (org_id, id),
    CONSTRAINT fk_invoice_adjustments_adjusts FOREIGN KEY (org_id, adjusts_invoice_id)
        REFERENCES invoices (org_id, id),
    CONSTRAINT ck_invoice_adjustments_amount CHECK (amount <> 0),
    CONSTRAINT ck_invoice_adjustments_other CHECK (invoice_id <> adjusts_invoice_id)
);
CREATE INDEX ix_invoice_adjustments_adjusts ON invoice_adjustments (org_id, adjusts_invoice_id);

-- Money received for an invoice. What is still owed is the total minus the confirmed payments; remaining_after only
-- repeats what the receipt said on that day.
CREATE TABLE payments (
    id              UUID PRIMARY KEY,
    org_id          UUID           NOT NULL,
    invoice_id      UUID           NOT NULL,
    receipt_no      VARCHAR(20)    NOT NULL,
    method          VARCHAR(20)    NOT NULL,
    amount          NUMERIC(12, 0) NOT NULL,
    remaining_after NUMERIC(12, 0) NOT NULL,
    paid_on         DATE           NOT NULL,
    note            VARCHAR(300),
    status          VARCHAR(20)    NOT NULL,
    recorded_by     UUID           NOT NULL REFERENCES users (id),
    cancelled_at    TIMESTAMP WITH TIME ZONE,
    cancelled_by    UUID REFERENCES users (id),
    cancel_reason   VARCHAR(300),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_payments_org_id UNIQUE (org_id, id),
    CONSTRAINT uq_payments_receipt UNIQUE (org_id, receipt_no),
    CONSTRAINT fk_payments_invoice FOREIGN KEY (org_id, invoice_id) REFERENCES invoices (org_id, id),
    CONSTRAINT ck_payments_method CHECK (method IN ('CASH', 'TRANSFER')),
    CONSTRAINT ck_payments_amount CHECK (amount > 0 AND remaining_after >= 0),
    CONSTRAINT ck_payments_state CHECK (
        (status = 'CONFIRMED' AND cancelled_at IS NULL)
        OR (status = 'CANCELLED' AND cancelled_at IS NOT NULL AND cancel_reason IS NOT NULL))
);
CREATE INDEX ix_payments_invoice ON payments (org_id, invoice_id);
