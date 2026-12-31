package com.tutorhub.tuition.service;

import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.service.Roster;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.tuition.entity.ExcusedAbsenceRule;
import com.tutorhub.tuition.entity.InvoiceLesson;
import com.tutorhub.tuition.entity.LessonOutcome;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The lessons planned for one class in one month and what happened to them: docs/design/tuition.md section 2.
 *
 * @param lessons without make-up lessons; moved lessons stay in the month they were planned for
 * @param makeups make-up lessons by the lesson they replace
 * @param marks saved attendance by lesson and enrollment, for both kinds of lessons
 */
record ClassMonth(List<ClassSession> lessons, Map<UUID, List<ClassSession>> makeups,
        Map<UUID, Map<UUID, AttendanceStatus>> marks) {

    /** Whether at least one lesson was planned while the student was enrolled. */
    boolean covers(Enrollment e) {
        return lessons.stream().anyMatch(s -> e.covers(s.getOriginalDate()));
    }

    /** The student's own lessons; the ones without attendance are reported by {@link #unmarked} instead. */
    List<InvoiceLesson> of(Enrollment e, ExcusedAbsenceRule rule) {
        return lessons.stream().filter(s -> e.covers(s.getOriginalDate())).map(s -> lesson(e, s, rule))
                .filter(Objects::nonNull).toList();
    }

    private InvoiceLesson lesson(Enrollment e, ClassSession session, ExcusedAbsenceRule rule) {
        LocalDate madeUpOn = madeUpOn(e, session);
        if (session.getStatus() == SessionStatus.CANCELLED) {
            return new InvoiceLesson(session.getOriginalDate(), LessonOutcome.CANCELLED, madeUpOn, madeUpOn != null);
        }
        AttendanceStatus status = mark(session, e);
        if (status == null) {
            return null;
        }
        boolean charged = status != AttendanceStatus.ABSENT_EXCUSED || madeUpOn != null
                || rule == ExcusedAbsenceRule.CHARGE;
        return new InvoiceLesson(session.getOriginalDate(), LessonOutcome.valueOf(status.name()), madeUpOn, charged);
    }

    /** Missing the make-up lesson without permission counts as well: the place was kept for the student. */
    private LocalDate madeUpOn(Enrollment e, ClassSession original) {
        return makeups.getOrDefault(original.getId(), List.of()).stream()
                .filter(m -> mark(m, e) != null && mark(m, e) != AttendanceStatus.ABSENT_EXCUSED)
                .map(ClassSession::getDate).findFirst().orElse(null);
    }

    /** How many of these students still need attendance in a planned lesson. */
    int unmarked(ClassSession session, List<Enrollment> enrolled) {
        return session.getStatus() == SessionStatus.CANCELLED ? 0 : (int) enrolled.stream()
                .filter(e -> Roster.belongs(e, session) && mark(session, e) == null).count();
    }

    private AttendanceStatus mark(ClassSession session, Enrollment e) {
        return marks.getOrDefault(session.getId(), Map.of()).get(e.getId());
    }
}
