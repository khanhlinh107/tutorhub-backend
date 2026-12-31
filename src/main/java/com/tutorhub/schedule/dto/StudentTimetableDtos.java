package com.tutorhub.schedule.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.SessionStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** What a student and the parents see of lessons. Notes that teachers write for themselves are left out. */
public final class StudentTimetableDtos {

    private StudentTimetableDtos() {
    }

    /**
     * @param makeupFor the day of the lesson this one makes up, or null
     * @param makeups days on which this lesson is made up
     * @param attendance null until attendance was taken
     */
    public record StudentLesson(UUID id, UUID classId, String className, String subject, LocalDate date,
            @JsonFormat(pattern = "HH:mm") LocalTime startTime, @JsonFormat(pattern = "HH:mm") LocalTime endTime,
            String teacher, String room, SessionStatus status, String cancelReason, LocalDate makeupFor,
            List<LocalDate> makeups, AttendanceStatus attendance, Integer minutesLate) {
    }

    /**
     * A month over all classes. A lesson and its make-up lesson count once.
     *
     * @param attended lessons attended or made up, out of {@code total} lessons with attendance
     * @param late lessons the student came to late
     * @param percent null without lessons
     */
    public record StudentAttendance(YearMonth month, int attended, int total, int late, Integer percent) {
    }
}
