package com.tutorhub.studyclass.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.student.entity.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One period of a student in a class; both dates are inclusive. Rows are never deleted: leaving ends the
 * row and coming back creates a new one.
 */
@Entity
@Table(name = "enrollments")
public class Enrollment extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EnrollmentStatus status;

    @Column(name = "active_marker")
    private Boolean activeMarker;

    /** Applies to every invoice issued from now on. */
    @Embedded
    private Discount discount;

    protected Enrollment() {
    }

    public Enrollment(StudyClass studyClass, Student student, LocalDate startDate) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.student = student;
        this.startDate = startDate;
        this.status = EnrollmentStatus.ACTIVE;
        this.activeMarker = Boolean.TRUE;
        this.discount = Discount.NONE;
    }

    /** @param lastDay the day before {@code startDate} when the student never started */
    public void withdraw(LocalDate lastDay) {
        endDate = lastDay;
        status = EnrollmentStatus.WITHDRAWN;
        activeMarker = null;
    }

    /** Both dates are inclusive. */
    public boolean covers(LocalDate day) {
        return !day.isBefore(startDate) && (endDate == null || !day.isAfter(endDate));
    }

    /**
     * Whether the student belongs to the class now, which opens its files. Leaving ends this at once, although the
     * last day still counts for tuition.
     */
    public boolean isCurrent() {
        return status == EnrollmentStatus.ACTIVE && covers(BusinessTime.today())
                && studyClass.getStatus() != ClassStatus.DRAFT;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public Student getStudent() {
        return student;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public EnrollmentStatus getStatus() {
        return status;
    }

    public Discount getDiscount() {
        return discount;
    }

    public void setDiscount(Discount discount) {
        this.discount = discount;
    }
}
