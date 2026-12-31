package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Money that arrived in the bank account of an organization, as reported by a payment gateway. */
@Entity
@Table(name = "payment_events")
public class PaymentEvent extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private String provider;

    /** The gateway's number of the transfer; the same one is never recorded twice. */
    @Column(name = "provider_event_id", nullable = false, updatable = false, length = 100)
    private String providerEventId;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal amount;

    @Column(name = "content", nullable = false, updatable = false, length = 500)
    private String content;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /** The invoice named in the content, or null. The money may still go to another one. */
    @Column(name = "invoice_id", updatable = false)
    private UUID invoiceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentEventStatus status;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "rejected_by")
    private UUID rejectedBy;

    @Column(name = "reject_reason", length = 300)
    private String rejectReason;

    protected PaymentEvent() {
    }

    public PaymentEvent(UUID orgId, String provider, String providerEventId, BigDecimal amount, String content,
            Instant occurredAt, UUID invoiceId) {
        this.orgId = orgId;
        this.provider = provider;
        this.providerEventId = providerEventId;
        this.amount = amount;
        this.content = content;
        this.occurredAt = occurredAt;
        this.invoiceId = invoiceId;
        this.status = PaymentEventStatus.PENDING;
    }

    public void match() {
        status = PaymentEventStatus.MATCHED;
    }

    public void reject(UUID userId, Instant now, String reason) {
        status = PaymentEventStatus.REJECTED;
        rejectedAt = now;
        rejectedBy = userId;
        rejectReason = reason;
    }

    /** Asks the owner again, after a rejection by mistake or when one of its payments was cancelled. */
    public void reopen() {
        status = PaymentEventStatus.PENDING;
        rejectedAt = null;
        rejectedBy = null;
        rejectReason = null;
    }

    public UUID getOrgId() {
        return orgId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getContent() {
        return content;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getInvoiceId() {
        return invoiceId;
    }

    public PaymentEventStatus getStatus() {
        return status;
    }

    public Instant getRejectedAt() {
        return rejectedAt;
    }

    public UUID getRejectedBy() {
        return rejectedBy;
    }

    public String getRejectReason() {
        return rejectReason;
    }
}
