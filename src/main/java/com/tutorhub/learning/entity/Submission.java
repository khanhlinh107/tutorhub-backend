package com.tutorhub.learning.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.studyclass.entity.Enrollment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** The work of one student for an assignment and its grade. Handing in again replaces the work. */
@Entity
@Table(name = "submissions")
public class Submission extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false, updatable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false, updatable = false)
    private Enrollment enrollment;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;

    @Column(name = "content", length = 10000)
    private String content;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "score", precision = 5, scale = 2)
    private BigDecimal score;

    @Column(name = "feedback", length = 2000)
    private String feedback;

    @Column(name = "graded_at")
    private Instant gradedAt;

    @Column(name = "graded_by")
    private UUID gradedBy;

    @Column(name = "grade_published_at")
    private Instant gradePublishedAt;

    protected Submission() {
    }

    public Submission(Assignment assignment, Enrollment enrollment) {
        this.orgId = assignment.getOrgId();
        this.assignment = assignment;
        this.enrollment = enrollment;
    }

    /** A grade that nobody has seen yet belonged to the previous work, so it goes away with it. */
    public void handIn(String newContent, Instant at) {
        attemptNo++;
        content = newContent;
        submittedAt = at.truncatedTo(ChronoUnit.MICROS);
        score = null;
        feedback = null;
        gradedAt = null;
        gradedBy = null;
    }

    public void grade(BigDecimal newScore, String newFeedback, UUID by) {
        score = newScore;
        feedback = newFeedback;
        gradedBy = by;
        gradedAt = now();
    }

    public void publishGrade() {
        gradePublishedAt = now();
    }

    /** A student of the class may replace the work until the deadline, if the teacher allows it. */
    public boolean isReplaceable() {
        return assignment.isAllowResubmit() && !assignment.isOverdue() && gradePublishedAt == null;
    }

    public long getMinutesLate() {
        return assignment.minutesLate(submittedAt);
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public int getAttemptNo() {
        return attemptNo;
    }

    public String getContent() {
        return content;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public BigDecimal getScore() {
        return score;
    }

    public String getFeedback() {
        return feedback;
    }

    public Instant getGradedAt() {
        return gradedAt;
    }

    public UUID getGradedBy() {
        return gradedBy;
    }

    public Instant getGradePublishedAt() {
        return gradePublishedAt;
    }
}
