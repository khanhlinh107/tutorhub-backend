package com.tutorhub.organization.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "organizations")
public class Organization extends BaseEntity {

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "slug", nullable = false, updatable = false, length = 80)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(name = "model", nullable = false, length = 20)
    private OrganizationModel model;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AccessStatus status;

    @Column(name = "bank_bin", length = 6)
    private String bankBin;

    @Column(name = "bank_account_no", length = 19)
    private String bankAccountNo;

    @Column(name = "bank_account_name", length = 120)
    private String bankAccountName;

    protected Organization() {
    }

    public Organization(String name, String slug) {
        this.name = name;
        this.slug = slug;
        this.model = OrganizationModel.SMALL_CLASS;
        this.status = AccessStatus.ACTIVE;
    }

    public void setBankAccount(String bin, String accountNo, String accountName) {
        this.bankBin = bin;
        this.bankAccountNo = accountNo;
        this.bankAccountName = accountName;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public OrganizationModel getModel() {
        return model;
    }

    public void setModel(OrganizationModel model) {
        this.model = model;
    }

    public AccessStatus getStatus() {
        return status;
    }

    public void setStatus(AccessStatus status) {
        this.status = status;
    }

    public String getBankBin() {
        return bankBin;
    }

    public String getBankAccountNo() {
        return bankAccountNo;
    }

    public String getBankAccountName() {
        return bankAccountName;
    }
}
