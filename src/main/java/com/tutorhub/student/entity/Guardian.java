package com.tutorhub.student.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.text.SearchText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

/** A parent or other contact. One guardian can be linked to several students (siblings). */
@Entity
@Table(name = "guardians")
public class Guardian extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    /** Null until the guardian accepts an invitation. */
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "search_text", nullable = false, length = 1000)
    private String searchText;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProfileStatus status;

    protected Guardian() {
    }

    public Guardian(UUID orgId, String fullName, String email, String phone) {
        this.orgId = orgId;
        this.status = ProfileStatus.ACTIVE;
        setProfile(fullName, email, phone);
    }

    public final void setProfile(String fullName, String email, String phone) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.searchText = SearchText.of(fullName, email, phone);
    }

    public UUID getOrgId() {
        return orgId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public ProfileStatus getStatus() {
        return status;
    }

    public void setStatus(ProfileStatus status) {
        this.status = status;
    }
}
