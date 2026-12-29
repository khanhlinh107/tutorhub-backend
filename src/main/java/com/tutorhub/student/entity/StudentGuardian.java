package com.tutorhub.student.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A guardian sees the student only while the link is confirmed and not ended. */
@Entity
@Table(name = "student_guardians")
public class StudentGuardian extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guardian_id", nullable = false, updatable = false)
    private Guardian guardian;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship", nullable = false, length = 20)
    private Relationship relationship;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "active_marker")
    private Boolean activeMarker;

    protected StudentGuardian() {
    }

    /** Created by the owner, which is the confirmation. */
    public StudentGuardian(Student student, Guardian guardian, Relationship relationship) {
        this.orgId = student.getOrgId();
        this.student = student;
        this.guardian = guardian;
        this.relationship = relationship;
        this.confirmedAt = Instant.now();
        this.activeMarker = Boolean.TRUE;
    }

    /** Ends the link; the row stays as history. */
    public void end() {
        endedAt = Instant.now();
        activeMarker = null;
    }

    public Student getStudent() {
        return student;
    }

    public Guardian getGuardian() {
        return guardian;
    }

    public Relationship getRelationship() {
        return relationship;
    }
}
