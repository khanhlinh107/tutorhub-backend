package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** The difference a later invoice charges (positive) or gives back (negative) for an earlier one. */
@Entity
@Table(name = "invoice_adjustments")
public class InvoiceAdjustment extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "adjusts_invoice_id", nullable = false, updatable = false)
    private Invoice adjusted;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal amount;

    protected InvoiceAdjustment() {
    }

    InvoiceAdjustment(Invoice invoice, Invoice adjusted, BigDecimal amount) {
        this.orgId = invoice.getOrgId();
        this.invoice = invoice;
        this.adjusted = adjusted;
        this.amount = amount;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public Invoice getAdjusted() {
        return adjusted;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
