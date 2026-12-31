package com.tutorhub.schedule.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.room.entity.Room;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.Schedule;
import com.tutorhub.schedule.entity.SessionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Dates and times are Vietnam local values, so clients never convert time zones. */
public final class ScheduleDtos {

    private static final String HH_MM = "HH:mm";

    private ScheduleDtos() {
    }

    /** {@code id} is the membership id, the same id as in the teacher list. */
    public record TeacherRef(UUID id, String fullName) {

        public static TeacherRef of(Membership m) {
            return new TeacherRef(m.getId(), m.getUser().getFullName());
        }
    }

    public record RoomRef(UUID id, String name, int capacity) {

        public static RoomRef of(Room r) {
            return r == null ? null : new RoomRef(r.getId(), r.getName(), r.getCapacity());
        }
    }

    /** Teachers and rooms the caller may choose for a class. Rooms are empty outside centers. */
    public record ScheduleOptions(List<TeacherRef> teachers, List<RoomRef> rooms) {
    }

    public record ScheduleResponse(UUID id, DayOfWeek dayOfWeek, @JsonFormat(pattern = HH_MM) LocalTime startTime,
            @JsonFormat(pattern = HH_MM) LocalTime endTime, LocalDate from, LocalDate to, TeacherRef teacher, RoomRef room) {

        public static ScheduleResponse of(Schedule s) {
            return new ScheduleResponse(s.getId(), s.getDayOfWeek(), s.getStartTime(), s.getEndTime(),
                    s.getEffectiveFrom(), s.getEffectiveTo(), TeacherRef.of(s.getTeacher()), RoomRef.of(s.getRoom()));
        }
    }

    /**
     * Repeats on every chosen weekday; both dates are inclusive. Without {@code teacherId} the class's only
     * teacher is used, or the owner.
     */
    public record CreateScheduleRequest(@NotEmpty Set<@NotNull DayOfWeek> daysOfWeek, @NotNull LocalTime startTime,
            @NotNull LocalTime endTime, @NotNull LocalDate from, @NotNull LocalDate to, UUID teacherId, UUID roomId) {
    }

    /** Applies from {@code from}; without {@code change} the schedule stops there. */
    public record UpdateScheduleRequest(@NotNull LocalDate from, @Valid ScheduleChange change) {
    }

    public record ScheduleChange(@NotNull DayOfWeek dayOfWeek, @NotNull LocalTime startTime,
            @NotNull LocalTime endTime, UUID teacherId, UUID roomId) {
    }

    /** {@code kept} counts later lessons that stay because they have a make-up lesson. */
    public record ScheduleResult(List<ScheduleResponse> schedules, int created, int removed, int kept) {
    }

    public record Slot(@NotNull LocalDate date, @NotNull LocalTime startTime, @NotNull LocalTime endTime,
            UUID teacherId, UUID roomId) {
    }

    /** Send either {@code slot} to move, or {@code status} CANCELLED or SCHEDULED to cancel or restore. */
    public record UpdateSessionRequest(@Valid Slot slot, SessionStatus status, @Size(max = 300) String reason) {
    }

    /** {@code date} is the day of the lesson; {@code originalDate} is the day before any move. */
    public record SessionResponse(UUID id, UUID classId, String className, String subject, UUID scheduleId,
            LocalDate date, @JsonFormat(pattern = HH_MM) LocalTime startTime,
            @JsonFormat(pattern = HH_MM) LocalTime endTime, LocalDate originalDate, TeacherRef teacher, RoomRef room,
            SessionStatus status, String cancelReason, LinkedSession makeupOf,
            List<LinkedSession> makeups) {

        public static SessionResponse of(ClassSession s, List<ClassSession> makeups) {
            return new SessionResponse(s.getId(), s.getStudyClass().getId(), s.getStudyClass().getName(),
                    s.getStudyClass().getSubject(), s.getSchedule() == null ? null : s.getSchedule().getId(),
                    s.getDate(), s.getStartTime(), s.getEndTime(), s.getOriginalDate(), TeacherRef.of(s.getTeacher()),
                    RoomRef.of(s.getRoom()), s.getStatus(), s.getCancelReason(),
                    s.getMakeupOf() == null ? null : LinkedSession.of(s.getMakeupOf()),
                    makeups.stream().map(LinkedSession::of).toList());
        }
    }

    public record LinkedSession(UUID id, LocalDate date, SessionStatus status) {

        public static LinkedSession of(ClassSession s) {
            return new LinkedSession(s.getId(), s.getDate(), s.getStatus());
        }
    }

    public enum ConflictKind {
        TEACHER, ROOM, CLASS
    }

    /**
     * Lessons of one class that overlap, grouped when they repeat weekly.
     *
     * @param name the teacher or room that is busy; the class itself for CLASS
     * @param className the class that occupies it, or null when the caller may not see that class
     */
    public record Conflict(ConflictKind kind, String name, String className, DayOfWeek dayOfWeek,
            @JsonFormat(pattern = HH_MM) LocalTime startTime, @JsonFormat(pattern = HH_MM) LocalTime endTime,
            LocalDate firstDate, int count) {

        public Conflict times(int count) {
            return new Conflict(kind, name, className, dayOfWeek, startTime, endTime, firstDate, count);
        }
    }

    /** Details of SCHEDULE_CONFLICT. The free lists only hold what is free for every requested lesson. */
    public record ConflictDetails(List<Conflict> conflicts, List<RoomRef> freeRooms, List<TeacherRef> freeTeachers) {
    }
}
