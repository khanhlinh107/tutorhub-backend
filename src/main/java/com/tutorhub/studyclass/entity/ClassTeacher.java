package com.tutorhub.studyclass.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.organization.entity.Membership;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/** Who teaches a class and when. A teacher sees the class only while the assignment is current. */
@Entity
@Table(name = "class_teachers")
public class ClassTeacher extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membership_id", nullable = false, updatable = false)
    private Membership membership;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "active_marker")
    private Boolean activeMarker;

    protected ClassTeacher() {
    }

    public ClassTeacher(StudyClass studyClass, Membership membership, LocalDate startDate) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.membership = membership;
        this.startDate = startDate;
        this.activeMarker = Boolean.TRUE;
    }

    /** Ends the assignment; the row stays as history. */
    public void end(LocalDate date) {
        endDate = date;
        activeMarker = null;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public Membership getMembership() {
        return membership;
    }

    public LocalDate getStartDate() {
        return startDate;
    }
}
