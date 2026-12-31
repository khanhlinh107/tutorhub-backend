package com.tutorhub.schedule.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.room.entity.Room;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** One weekday of a class's weekly schedule; both dates are inclusive. A change ends the row and starts a new one. */
@Entity
@Table(name = "schedules")
public class Schedule extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_membership_id", nullable = false, updatable = false)
    private Membership teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", updatable = false)
    private Room room;

    @Column(name = "day_of_week", nullable = false, updatable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false, updatable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false, updatable = false)
    private LocalTime endTime;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to", nullable = false)
    private LocalDate effectiveTo;

    protected Schedule() {
    }

    public Schedule(StudyClass studyClass, Membership teacher, Room room, DayOfWeek day, LocalTime startTime,
            LocalTime endTime, LocalDate effectiveFrom, LocalDate effectiveTo) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.teacher = teacher;
        this.room = room;
        this.dayOfWeek = day.getValue();
        this.startTime = startTime;
        this.endTime = endTime;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
    }

    /** Stops the schedule before {@code day}. A schedule that never ran ends one day before it starts. */
    public void endBefore(LocalDate day) {
        LocalDate last = day.minusDays(1);
        if (last.isBefore(effectiveTo)) {
            effectiveTo = last.isBefore(effectiveFrom) ? effectiveFrom.minusDays(1) : last;
        }
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public Membership getTeacher() {
        return teacher;
    }

    public Room getRoom() {
        return room;
    }

    public DayOfWeek getDayOfWeek() {
        return DayOfWeek.of(dayOfWeek);
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }
}
