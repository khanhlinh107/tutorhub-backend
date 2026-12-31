package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Money received for an invoice. Several payments may pay one invoice; each has its own receipt. */
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    public static final String RECEIPT_PREFIX = "BL";

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @Column(name = "receipt_no", nullable = false, updatable = false, length = 20)
    private String receiptNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, updatable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal amount;

    /** What was owed right after this payment, as printed on the receipt. */
    @Column(name = "remaining_after", nullable = false, updatable = false, precision = 12)
    private BigDecimal remainingAfter;

    /** The day the money was received, which may be earlier than the day it was recorded. */
    @Column(name = "paid_on", nullable = false, updatable = false)
    private LocalDate paidOn;

    @Column(name = "note", updatable = false, length = 300)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    /** The bank transfer this money came from, or null when it was recorded by hand. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", updatable = false)
    private PaymentEvent event;

    /** Null when a bank transfer was matched automatically. */
    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private UUID cancelledBy;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    protected Payment() {
    }

    public Payment(Invoice invoice, String receiptNo, PaymentMethod method, BigDecimal amount,
            BigDecimal remainingAfter, LocalDate paidOn, String note, PaymentEvent event, UUID userId) {
        this.orgId = invoice.getOrgId();
        this.invoice = invoice;
        this.receiptNo = receiptNo;
        this.method = method;
        this.amount = amount;
        this.remainingAfter = remainingAfter;
        this.paidOn = paidOn;
        this.note = note;
        this.event = event;
        this.status = PaymentStatus.CONFIRMED;
        this.recordedBy = userId;
    }

    public void cancel(UUID userId, Instant now, String reason) {
        status = PaymentStatus.CANCELLED;
        cancelledAt = now;
        cancelledBy = userId;
        cancelReason = reason;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getRemainingAfter() {
        return remainingAfter;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public String getNote() {
        return note;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public PaymentEvent getEvent() {
        return event;
    }

    public UUID getRecordedBy() {
        return recordedBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public UUID getCancelledBy() {
        return cancelledBy;
    }

    public String getCancelReason() {
        return cancelReason;
    }
}
