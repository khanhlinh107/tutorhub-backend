package com.tutorhub.learning.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.studyclass.entity.ClassStatus;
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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Homework of a class. After the deadline it still accepts first submissions, marked late, until it is closed. */
@Entity
@Table(name = "assignments")
public class Assignment extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 5000)
    private String description;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "max_score", nullable = false)
    private int maxScore;

    @Column(name = "allow_resubmit", nullable = false)
    private boolean allowResubmit;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssignmentStatus status;

    protected Assignment() {
    }

    public Assignment(StudyClass studyClass, AssignmentStatus status) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.status = status;
    }

    public void setDetails(String title, String description, LocalDateTime dueAt, int maxScore,
            boolean allowResubmit) {
        this.title = title;
        this.description = description;
        this.dueAt = dueAt.atZone(BusinessTime.ZONE).toInstant();
        this.maxScore = maxScore;
        this.allowResubmit = allowResubmit;
    }

    /** Whole minutes after the deadline; 0 is on time. Work handed in at 21:00:59 is on time for 21:00. */
    public long minutesLate(Instant submittedAt) {
        return Math.max(0, ChronoUnit.MINUTES.between(dueAt, submittedAt));
    }

    public boolean isOverdue() {
        return minutesLate(Instant.now()) > 0;
    }

    public boolean acceptsWork() {
        return status == AssignmentStatus.PUBLISHED && studyClass.getStatus() == ClassStatus.ACTIVE;
    }

    /** An assignment is for the students who are in the class on the day of the deadline. */
    public boolean isFor(Enrollment enrollment) {
        return enrollment.covers(getDueDate());
    }

    public UUID getOrgId() {
        return orgId;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    /** Vietnam time. */
    public LocalDateTime getDueAt() {
        return dueAt.atZone(BusinessTime.ZONE).toLocalDateTime();
    }

    private LocalDate getDueDate() {
        return BusinessTime.dateOf(dueAt);
    }

    public int getMaxScore() {
        return maxScore;
    }

    public boolean isAllowResubmit() {
        return allowResubmit;
    }

    public AssignmentStatus getStatus() {
        return status;
    }

    public void setStatus(AssignmentStatus status) {
        this.status = status;
    }
}
