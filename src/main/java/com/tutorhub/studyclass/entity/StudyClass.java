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
    }
}
