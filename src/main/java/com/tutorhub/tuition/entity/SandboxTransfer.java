package com.tutorhub.tuition.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;

/** A made-up transfer in the bank of the test gateway. */
@Entity
@Table(name = "sandbox_transfers")
public class SandboxTransfer extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12)
    private BigDecimal amount;

    @Column(name = "content", nullable = false, updatable = false, length = 500)
    private String content;

    protected SandboxTransfer() {
    }

    public SandboxTransfer(UUID orgId, BigDecimal amount, String content) {
        this.orgId = orgId;
        this.amount = amount;
        this.content = content;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getContent() {
        return content;
    }
}
