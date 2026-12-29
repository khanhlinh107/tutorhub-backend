package com.tutorhub.registration.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.text.SearchText;
import com.tutorhub.student.entity.Relationship;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A family asking for a place. It becomes a student and an enrollment only when the owner approves it. */
@Entity
@Table(name = "registration_requests")
public class RegistrationRequest extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    /** Set when approved. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "enrollment_id")
    private Enrollment enrollment;

    @Column(name = "student_name", nullable = false, length = 120)
    private String studentName;

    /** Normalized name, so "Nguyễn Minh An" and "nguyen minh an" count as the same request. */
    @Column(name = "student_key", nullable = false, length = 500)
    private String studentKey;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "guardian_name", nullable = false, length = 120)
    private String guardianName;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship", nullable = false, length = 20)
    private Relationship relationship;

    @Column(name = "contact_email", nullable = false, updatable = false, length = 254)
    private String contactEmail;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(name = "verify_token_hash", nullable = false, length = 64)
    private String verifyTokenHash;

    @Column(name = "verify_expires_at", nullable = false)
    private Instant verifyExpiresAt;

    @Column(name = "contact_verified_at")
    private Instant contactVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RegistrationStatus status;

    @Column(name = "open_marker")
    private Boolean openMarker;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    protected RegistrationRequest() {
    }

    public RegistrationRequest(StudyClass studyClass, String contactEmail) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.contactEmail = contactEmail;
        this.status = RegistrationStatus.UNVERIFIED;
        this.openMarker = Boolean.TRUE;
    }

    public void setDetails(String studentName, LocalDate dateOfBirth, String guardianName, Relationship relationship,
            String contactPhone) {
        this.studentName = studentName;
        this.studentKey = SearchText.normalize(studentName);
        this.dateOfBirth = dateOfBirth;
        this.guardianName = guardianName;
        this.relationship = relationship;
        this.contactPhone = contactPhone;
    }

    /** Replaces the emailed link; an older one stops working. */
    public void setVerification(String tokenHash, Instant expiresAt) {
        this.verifyTokenHash = tokenHash;
        this.verifyExpiresAt = expiresAt;
    }

    public void confirmContact(Instant now) {
        contactVerifiedAt = now;
        status = RegistrationStatus.PENDING;
    }

    public void waitlist(UUID userId, String note) {
        decide(RegistrationStatus.WAITLISTED, userId, note);
    }

    public void reject(UUID userId, String note) {
        decide(RegistrationStatus.REJECTED, userId, note);
        openMarker = null;
    }

    public void approve(Enrollment created, UUID userId, String note) {
        decide(RegistrationStatus.APPROVED, userId, note);
        openMarker = null;
        enrollment = created;
    }

    private void decide(RegistrationStatus next, UUID userId, String note) {
        status = next;
        decisionNote = note;
        decidedAt = Instant.now();
        decidedBy = userId;
    }

    public UUID getOrgId() {
        return orgId;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public String getStudentName() {
        return studentName;
    }

    public String getStudentKey() {
        return studentKey;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getGuardianName() {
        return guardianName;
    }

    public Relationship getRelationship() {
        return relationship;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public Instant getVerifyExpiresAt() {
        return verifyExpiresAt;
    }

    public Instant getContactVerifiedAt() {
        return contactVerifiedAt;
    }

    public RegistrationStatus getStatus() {
        return status;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
