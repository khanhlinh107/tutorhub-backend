package com.tutorhub.schedule.service;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.schedule.dto.StudentTimetableDtos.StudentAttendance;
import com.tutorhub.schedule.dto.StudentTimetableDtos.StudentLesson;
import com.tutorhub.schedule.entity.Attendance;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.repository.AttendanceRepository;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.student.service.StudentAccess;
import com.tutorhub.studyclass.entity.Enrollment;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lessons and attendance of one student over all classes (FR13, FR14). */
@Service
@Transactional(readOnly = true)
public class StudentTimetableService {

    private final StudentAccess students;
    private final ClassSessionRepository sessions;
    private final AttendanceRepository attendance;
    private final Roster roster;

    public StudentTimetableService(StudentAccess students, ClassSessionRepository sessions,
            AttendanceRepository attendance, Roster roster) {
        this.students = students;
        this.sessions = sessions;
        this.attendance = attendance;
        this.roster = roster;
    }

    /** Both dates are inclusive. Contains the lessons the student belongs in, held, planned or cancelled. */
    public List<StudentLesson> lessons(CurrentUser user, UUID studentId, LocalDate from, LocalDate to) {
        LessonService.requireValidRange(from, to);
        List<Enrollment> enrollments = students.require(user, studentId).enrollments();
        List<ClassSession> found = enrollments.isEmpty() ? List.of() : sessions.findStartingIn(user.orgId(),
                enrollments.stream().map(e -> e.getStudyClass().getId()).distinct().toList(),
                BusinessTime.startOf(from), BusinessTime.startOf(to.plusDays(1)));
        if (found.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = found.stream().map(ClassSession::getId).toList();
        Map<UUID, Attendance> saved = attendance.findByOrgIdAndSessionIdInAndEnrollmentIdIn(user.orgId(), ids,
                        enrollments.stream().map(Enrollment::getId).toList()).stream()
                .collect(Collectors.toMap(a -> a.getSession().getId(), Function.identity()));
        Map<UUID, List<ClassSession>> makeups = sessions.findByOrgIdAndMakeupOfIdInOrderByStartsAt(user.orgId(), ids)
                .stream().collect(Collectors.groupingBy(m -> m.getMakeupOf().getId()));
        return found.stream().filter(s -> saved.containsKey(s.getId()) || belongs(enrollments, s))
                .map(s -> describe(s, saved.get(s.getId()), makeups.getOrDefault(s.getId(), List.of()).stream()
                        .filter(m -> belongs(enrollments, m)).map(ClassSession::getDate).toList())).toList();
    }

    /** Make-up lessons are only for the students who missed the original one. */
    private boolean belongs(List<Enrollment> enrollments, ClassSession session) {
        List<UUID> covering = enrollments.stream()
                .filter(e -> e.getStudyClass().getId().equals(session.getStudyClass().getId())
                        && Roster.belongs(e, session)).map(Enrollment::getId).toList();
        return !covering.isEmpty() && (session.getMakeupOf() == null
                || roster.of(session).stream().anyMatch(e -> covering.contains(e.getId())));
    }

    private static StudentLesson describe(ClassSession s, Attendance a, List<LocalDate> makeups) {
        return new StudentLesson(s.getId(), s.getStudyClass().getId(), s.getStudyClass().getName(),
                s.getStudyClass().getSubject(), s.getDate(), s.getStartTime(), s.getEndTime(),
                s.getTeacher().getUser().getFullName(), s.getRoom() == null ? null : s.getRoom().getName(),
                s.getStatus(), s.getCancelReason(),
                s.getMakeupOf() == null ? null : s.getMakeupOf().getDate(), makeups,
                a == null ? null : a.getStatus(), a == null ? null : a.getLateMinutes());
    }

    public StudentAttendance attendance(CurrentUser user, UUID studentId, YearMonth month) {
        List<UUID> enrollmentIds = students.require(user, studentId).enrollments().stream().map(Enrollment::getId)
                .toList();
        List<Attendance> saved = enrollmentIds.isEmpty() ? List.of() : attendance.findOfPeriod(user.orgId(),
                enrollmentIds, BusinessTime.startOf(month.atDay(1)),
                BusinessTime.startOf(month.plusMonths(1).atDay(1)));
        AttendanceCount count = AttendanceCount.of(saved);
        return new StudentAttendance(month, count.attended(), count.total(),
                (int) saved.stream().filter(a -> a.getStatus() == AttendanceStatus.LATE).count(), count.percent());
    }
}
