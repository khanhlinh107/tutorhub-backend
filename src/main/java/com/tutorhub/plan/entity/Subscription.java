package com.tutorhub.plan.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
public class Subscription extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_code", nullable = false, updatable = false, length = 20)
    private PlanCode planCode;

    @Column(name = "price_at_purchase", nullable = false, updatable = false)
    private BigDecimal priceAtPurchase;

    @Column(name = "starts_at", nullable = false, updatable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false, updatable = false)
    private Instant endsAt;

    @Column(name = "active_marker")
    private Boolean activeMarker;

    @Column(name = "activated_by", nullable = false, updatable = false)
    private UUID activatedBy;

    @Column(name = "note", updatable = false, length = 255)
    private String note;

    protected Subscription() {
    }

    public Subscription(UUID orgId, PlanCode planCode, BigDecimal priceAtPurchase, Instant startsAt, Instant endsAt, UUID activatedBy, String note) {
        this.orgId = orgId;
        this.planCode = planCode;
        this.priceAtPurchase = priceAtPurchase;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.activatedBy = activatedBy;
        this.note = note;
        this.activeMarker = Boolean.TRUE;
    }

    /** Ends this subscription; the row stays as history. */
    public void close() {
        activeMarker = null;
    }

    public UUID getOrgId() {
        return orgId;
    }

    public PlanCode getPlanCode() {
        return planCode;
    }

    public BigDecimal getPriceAtPurchase() {
        return priceAtPurchase;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Boolean getActiveMarker() {
        return activeMarker;
    }

    public UUID getActivatedBy() {
        return activatedBy;
    }

    public String getNote() {
        return note;
    }
}
