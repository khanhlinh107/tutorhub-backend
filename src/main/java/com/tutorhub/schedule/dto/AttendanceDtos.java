package com.tutorhub.schedule.dto;

import com.tutorhub.schedule.dto.ScheduleDtos.SessionResponse;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.SessionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    /** {@code version} must be sent back when saving. Students are sorted by given name. */
    public record AttendanceSheet(SessionResponse session, int version, List<SheetRow> students,
            List<AttendanceEdit> history) {
    }

    /**
     * @param status null while nothing has been saved for the student
     * @param previous status in the last lesson that was held before this one, or null
     */
    public record SheetRow(UUID enrollmentId, UUID studentId, String code, String fullName, AttendanceStatus status,
            Integer lateMinutes, String note, AttendanceStatus previous) {
    }

    /** One change of a saved status, newest first. */
    public record AttendanceEdit(Instant at, String by, String studentName, AttendanceStatus from,
            AttendanceStatus to, String reason) {
    }

    /**
     * The first save must contain every student; later ones may contain only the changed rows.
     *
     * @param reason required when something saved on an earlier day changes
     */
    public record SaveAttendanceRequest(@NotNull Integer version,
            @NotNull @Size(max = 1000) List<@NotNull @Valid AttendanceRecord> records,
            @Size(max = 300) String reason) {
    }

    public record AttendanceRecord(@NotNull UUID enrollmentId, @NotNull AttendanceStatus status,
            @Min(1) @Max(300) Integer lateMinutes, @Size(max = 300) String note) {
    }

    /** One month of a class. {@code warnBelow} is the percentage under which a student needs attention. */
    public record MonthlyAttendance(YearMonth month, int warnBelow, List<MonthlyLesson> lessons,
            List<MonthlyRow> students) {
    }

    public record MonthlyLesson(UUID id, LocalDate date, SessionStatus status, LocalDate makeupFor) {
    }

    /**
     * @param statuses saved status by lesson id
     * @param attended lessons attended or made up, out of {@code total} lessons with a saved status
     * @param percent null when nothing has been saved
     */
    public record MonthlyRow(UUID enrollmentId, UUID studentId, String code, String fullName,
            Map<UUID, AttendanceStatus> statuses, int attended, int total, Integer percent) {
    }
}
