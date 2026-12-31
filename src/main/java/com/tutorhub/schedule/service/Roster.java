package com.tutorhub.schedule.service;

import com.tutorhub.schedule.entity.Attendance;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.repository.AttendanceRepository;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Who belongs in a lesson. Attendance, make-up lessons and tuition all use this one rule. */
@Component
public class Roster {

    private final EnrollmentRepository enrollments;
    private final AttendanceRepository attendance;

    public Roster(EnrollmentRepository enrollments, AttendanceRepository attendance) {
        this.enrollments = enrollments;
        this.attendance = attendance;
    }

    /**
     * Students enrolled both on the planned day, which tuition counts, and on the day the lesson takes place.
     * A make-up lesson is only for students who still have to make up the original lesson.
     */
    public List<Enrollment> of(ClassSession session) {
        ClassSession planned = session.getMakeupOf() == null ? session : session.getMakeupOf();
        List<Enrollment> enrolled = enrolled(planned).stream().filter(e -> belongs(e, session)).toList();
        if (session.getMakeupOf() == null) {
            return enrolled;
        }
        Set<UUID> due = due(planned, session.getId());
        return enrolled.stream().filter(e -> due.contains(e.getId())).toList();
    }

    /** Whether the enrollment covers both the planned day and the day the lesson takes place. */
    public static boolean belongs(Enrollment enrollment, ClassSession session) {
        ClassSession planned = session.getMakeupOf() == null ? session : session.getMakeupOf();
        return enrollment.covers(planned.getOriginalDate()) && enrollment.covers(session.getDate());
    }

    /** Students of a cancelled lesson, or absent with permission from a held one, who have not made it up yet. */
    public boolean needsMakeup(ClassSession original) {
        return !due(original, null).isEmpty();
    }

    private Set<UUID> due(ClassSession original, UUID ignoredMakeup) {
        List<Attendance> saved = attendance.findOfLessonAndMakeups(original.getOrgId(), original.getId());
        Set<UUID> due = original.getStatus() == SessionStatus.HELD
                ? saved.stream().filter(a -> a.getSession().getId().equals(original.getId())
                        && a.getStatus() == AttendanceStatus.ABSENT_EXCUSED)
                        .map(a -> a.getEnrollment().getId()).collect(Collectors.toSet())
                : enrolled(original).stream().map(Enrollment::getId).collect(Collectors.toSet());
        saved.stream().filter(a -> !a.getSession().getId().equals(original.getId())
                        && !a.getSession().getId().equals(ignoredMakeup)
                        && a.getStatus() != AttendanceStatus.ABSENT_EXCUSED)
                .forEach(a -> due.remove(a.getEnrollment().getId()));
        return due;
    }

    private List<Enrollment> enrolled(ClassSession planned) {
        return enrollments.findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(planned.getOrgId(),
                        planned.getStudyClass().getId()).stream()
                .filter(e -> e.covers(planned.getOriginalDate())).toList();
    }
}
