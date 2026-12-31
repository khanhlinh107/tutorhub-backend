package com.tutorhub.integration.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/** A connection of an organization to an outside service. Disconnecting deletes the row. */
@Entity
@Table(name = "integrations")
public class Integration extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 20)
    private IntegrationType type;

    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private String provider;

    protected Integration() {
    }

    public Integration(UUID orgId, IntegrationType type, String provider) {
        this.orgId = orgId;
        this.type = type;
        this.provider = provider;
    }

    public UUID getOrgId() {
        return orgId;
    }

    public String getProvider() {
        return provider;
    }
}
