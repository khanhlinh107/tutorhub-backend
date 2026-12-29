package com.tutorhub.student.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.text.SearchText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "students")
public class Student extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    /** Null until the student accepts an invitation. */
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "search_text", nullable = false, length = 500)
    private String searchText;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProfileStatus status;

    protected Student() {
    }

    public Student(UUID orgId, String code, String fullName, LocalDate dateOfBirth) {
        this.orgId = orgId;
        this.status = ProfileStatus.ACTIVE;
        setProfile(code, fullName, dateOfBirth);
    }

    public final void setProfile(String code, String fullName, LocalDate dateOfBirth) {
        this.code = code;
        this.fullName = fullName;
        this.dateOfBirth = dateOfBirth;
        this.searchText = SearchText.of(fullName, code);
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

    public String getCode() {
        return code;
    }

    public String getFullName() {
        return fullName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public ProfileStatus getStatus() {
        return status;
    }

    public void setStatus(ProfileStatus status) {
        this.status = status;
    }
}
