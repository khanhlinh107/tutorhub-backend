package com.tutorhub.studyclass.entity;

import com.tutorhub.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "classes")
public class StudyClass extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "subject", nullable = false, length = 80)
    private String subject;

    @Column(name = "capacity", nullable = false)
    private int capacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ClassStatus status;

    /** Shown on the public admissions page; only an ACTIVE class can be. */
    @Column(name = "enrollment_open", nullable = false)
    private boolean enrollmentOpen;

    /** Schedule, fees or anything else the owner wants families to read. */
    @Column(name = "enrollment_info", length = 1000)
    private String enrollmentInfo;

    protected StudyClass() {
    }

    public StudyClass(UUID orgId, String name, String subject, int capacity, ClassStatus status) {
        this.orgId = orgId;
        this.status = status;
        setDetails(name, subject, capacity);
    }

    public final void setDetails(String name, String subject, int capacity) {
        this.name = name;
        this.subject = subject;
        this.capacity = capacity;
    }

    public void setEnrollment(boolean open, String info) {
        this.enrollmentOpen = open;
        this.enrollmentInfo = info;
    }

    public boolean acceptsRegistrations() {
        return enrollmentOpen && status == ClassStatus.ACTIVE;
    }

    public UUID getOrgId() {
        return orgId;
    }

    public String getName() {
        return name;
    }

    public String getSubject() {
        return subject;
    }

    public int getCapacity() {
        return capacity;
    }

    public ClassStatus getStatus() {
        return status;
    }

    public void setStatus(ClassStatus status) {
        this.status = status;
        if (status != ClassStatus.ACTIVE) {
            enrollmentOpen = false; // reopening the class must not publish it again by surprise
        }
    }

    public boolean isEnrollmentOpen() {
        return enrollmentOpen;
    }

    public String getEnrollmentInfo() {
        return enrollmentInfo;
    }
}
