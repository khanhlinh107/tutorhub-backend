package com.tutorhub.schedule.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.studyclass.entity.Enrollment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** One student in one lesson. Belongs to the enrollment, so a student who leaves and returns keeps both histories. */
@Entity
@Table(name = "attendance")
public class Attendance extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private ClassSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false, updatable = false)
    private Enrollment enrollment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceStatus status;

    @Column(name = "late_minutes")
    private Integer lateMinutes;

    @Column(name = "note", length = 300)
    private String note;

    /** The user who saved the current values. */
    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;

    protected Attendance() {
    }

    public Attendance(ClassSession session, Enrollment enrollment) {
        this.orgId = session.getOrgId();
        this.session = session;
        this.enrollment = enrollment;
    }

    /** Minutes are only kept for a late student. */
    public void set(AttendanceStatus newStatus, Integer newLateMinutes, String newNote, UUID userId) {
        status = newStatus;
        lateMinutes = newStatus == AttendanceStatus.LATE ? newLateMinutes : null;
        note = newNote == null || newNote.isBlank() ? null : newNote.strip();
        recordedBy = userId;
    }

    public ClassSession getSession() {
        return session;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public Integer getLateMinutes() {
        return lateMinutes;
    }

    public String getNote() {
        return note;
    }
}
