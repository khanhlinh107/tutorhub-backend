package com.tutorhub.schedule.entity;

import com.tutorhub.common.entity.BaseEntity;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.room.entity.Room;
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
import java.time.LocalTime;
import java.util.UUID;

/**
 * One lesson. {@code originalDate} stays when the lesson moves, because it decides the tuition month.
 * A make-up lesson points to the lesson it replaces and is never charged on its own (docs/design/tuition.md).
 */
@Entity
@Table(name = "class_sessions")
public class ClassSession extends BaseEntity {

    @Column(name = "org_id", nullable = false, updatable = false)
    private UUID orgId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private StudyClass studyClass;

    /** Null for lessons added by hand and for make-up lessons. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id", updatable = false)
    private Schedule schedule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_membership_id", nullable = false)
    private Membership teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private Room room;

    @Column(name = "original_date", nullable = false, updatable = false)
    private LocalDate originalDate;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SessionStatus status;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "makeup_of_session_id", updatable = false)
    private ClassSession makeupOf;

    @Column(name = "attendance_version", nullable = false)
    private int attendanceVersion;

    protected ClassSession() {
    }

    private ClassSession(StudyClass studyClass, Schedule schedule, ClassSession makeupOf, Membership teacher,
            Room room, LocalDate date, LocalTime startTime, LocalTime endTime) {
        this.orgId = studyClass.getOrgId();
        this.studyClass = studyClass;
        this.schedule = schedule;
        this.makeupOf = makeupOf;
        this.originalDate = date;
        this.status = SessionStatus.SCHEDULED;
        moveTo(teacher, room, date, startTime, endTime);
    }

    public static ClassSession ofSchedule(Schedule schedule, LocalDate date) {
        return new ClassSession(schedule.getStudyClass(), schedule, null, schedule.getTeacher(), schedule.getRoom(),
                date, schedule.getStartTime(), schedule.getEndTime());
    }

    public static ClassSession extra(StudyClass studyClass, Membership teacher, Room room, LocalDate date,
            LocalTime startTime, LocalTime endTime) {
        return new ClassSession(studyClass, null, null, teacher, room, date, startTime, endTime);
    }

    public static ClassSession makeup(ClassSession original, Membership teacher, Room room, LocalDate date,
            LocalTime startTime, LocalTime endTime) {
        return new ClassSession(original.studyClass, null, original, teacher, room, date, startTime, endTime);
    }

    public final void moveTo(Membership newTeacher, Room newRoom, LocalDate date, LocalTime startTime,
            LocalTime endTime) {
        teacher = newTeacher;
        room = newRoom;
        startsAt = BusinessTime.at(date, startTime);
        endsAt = BusinessTime.at(date, endTime);
    }

    public void cancel(String reason) {
        status = SessionStatus.CANCELLED;
        cancelReason = reason;
    }

    public void restore() {
        status = SessionStatus.SCHEDULED;
        cancelReason = null;
    }

    /** Every save counts, so somebody who still has the previous version cannot overwrite it. */
    public void attendanceSaved() {
        status = SessionStatus.HELD;
        attendanceVersion++;
    }

    /** The day the lesson takes place, which differs from {@link #getOriginalDate()} after a move. */
    public LocalDate getDate() {
        return BusinessTime.dateOf(startsAt);
    }

    public LocalTime getStartTime() {
        return BusinessTime.timeOf(startsAt);
    }

    public LocalTime getEndTime() {
        return BusinessTime.timeOf(endsAt);
    }

    public UUID getOrgId() {
        return orgId;
    }

    public StudyClass getStudyClass() {
        return studyClass;
    }

    public Schedule getSchedule() {
        return schedule;
    }

    public Membership getTeacher() {
        return teacher;
    }

    public Room getRoom() {
        return room;
    }

    public LocalDate getOriginalDate() {
        return originalDate;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public int getAttendanceVersion() {
        return attendanceVersion;
    }

    public ClassSession getMakeupOf() {
        return makeupOf;
    }
}
