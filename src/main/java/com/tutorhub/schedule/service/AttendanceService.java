package com.tutorhub.schedule.service;

import com.tutorhub.audit.entity.AuditEvent;
import com.tutorhub.audit.repository.AuditEventRepository;
import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.text.PersonNames;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceEdit;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceRecord;
import com.tutorhub.schedule.dto.AttendanceDtos.AttendanceSheet;
import com.tutorhub.schedule.dto.AttendanceDtos.MonthlyAttendance;
import com.tutorhub.schedule.dto.AttendanceDtos.MonthlyLesson;
import com.tutorhub.schedule.dto.AttendanceDtos.MonthlyRow;
import com.tutorhub.schedule.dto.AttendanceDtos.SaveAttendanceRequest;
import com.tutorhub.schedule.dto.AttendanceDtos.SheetRow;
import com.tutorhub.schedule.entity.Attendance;
import com.tutorhub.schedule.entity.AttendanceStatus;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.repository.AttendanceRepository;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.studyclass.entity.Enrollment;
import com.tutorhub.studyclass.repository.EnrollmentRepository;
import com.tutorhub.studyclass.service.ClassService;
import com.tutorhub.studyclass.service.EnrollmentPeriodChanged;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Attendance of whole lessons. Saving is one request for the class; every later change goes to the audit log. */
@Service
@Transactional(readOnly = true)
public class AttendanceService {

    static final int WARN_BELOW_PERCENT = 80;
    private static final String CHANGED = "ATTENDANCE_CHANGED";

    private final AttendanceRepository attendance;
    private final ClassSessionRepository sessions;
    private final EnrollmentRepository enrollments;
    private final LessonService lessons;
    private final ClassService classes;
    private final Roster roster;
    private final AuditService audit;
    private final AuditEventRepository auditEvents;
    private final UserRepository users;
    private final JsonMapper mapper;

    public AttendanceService(AttendanceRepository attendance, ClassSessionRepository sessions,
            EnrollmentRepository enrollments, LessonService lessons, ClassService classes, Roster roster,
            AuditService audit, AuditEventRepository auditEvents, UserRepository users, JsonMapper mapper) {
        this.attendance = attendance;
        this.sessions = sessions;
        this.enrollments = enrollments;
        this.lessons = lessons;
        this.classes = classes;
        this.roster = roster;
        this.audit = audit;
        this.auditEvents = auditEvents;
        this.users = users;
        this.mapper = mapper;
    }

    public AttendanceSheet get(CurrentUser user, UUID sessionId) {
        return sheet(lessons.requireVisible(user, sessionId));
    }

    @Transactional
    public AttendanceSheet save(CurrentUser user, UUID sessionId, SaveAttendanceRequest request) {
        ClassSession session = lessons.lockVisible(user, sessionId);
        requireRecordable(session);
        if (request.version() != session.getAttendanceVersion()) {
            throw ApiException.conflict("ATTENDANCE_CHANGED", "Somebody else saved this attendance; load it again");
        }
        Map<UUID, Attendance> saved = saved(session);
        Map<UUID, Enrollment> expected = expected(session, saved);
        requireComplete(session, request.records(), expected);

        boolean first = session.getStatus() != SessionStatus.HELD;
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
        List<Attendance> added = new ArrayList<>();
        for (AttendanceRecord item : request.records()) {
            Attendance current = saved.get(item.enrollmentId());
            Map<String, ?> before = current == null ? null : snapshot(current);
            if (current == null) {
                current = new Attendance(session, expected.get(item.enrollmentId()));
            }
            current.set(item.status(), item.lateMinutes(), item.note(), user.userId());
            if (before == null) {
                added.add(current);
            } else if (!before.equals(snapshot(current))) {
                recordChange(user, session, current, before, reason);
            }
        }
        attendance.saveAll(added);
        session.attendanceSaved();
        if (first || !added.isEmpty()) {
            audit.record(user, user.orgId(), "ATTENDANCE_RECORDED", "class_session", sessionId, null,
                    counts(request.records()));
        }
        attendance.flush();
        return sheet(session);
    }

    private static void requireRecordable(ClassSession session) {
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw ApiException.conflict("SESSION_CANCELLED", "The lesson is cancelled");
        }
        if (session.getDate().isAfter(BusinessTime.today())) {
            throw ApiException.conflict("SESSION_NOT_STARTED", "Attendance opens on the day of the lesson");
        }
    }

    /** Everybody who belongs in the lesson, plus rows saved earlier for students who no longer do. */
    private Map<UUID, Enrollment> expected(ClassSession session, Map<UUID, Attendance> saved) {
        Map<UUID, Enrollment> expected = new HashMap<>();
        roster.of(session).forEach(e -> expected.put(e.getId(), e));
        saved.values().forEach(a -> expected.putIfAbsent(a.getEnrollment().getId(), a.getEnrollment()));
        return expected;
    }

    private static void requireComplete(ClassSession session, List<AttendanceRecord> records,
            Map<UUID, Enrollment> expected) {
        long distinct = records.stream().map(AttendanceRecord::enrollmentId).distinct().count();
        if (distinct != records.size()) {
            throw ApiException.badRequest("DUPLICATE_STUDENT", "A student appears more than once");
        }
        if (records.stream().anyMatch(r -> !expected.containsKey(r.enrollmentId()))) {
            throw ApiException.badRequest("STUDENT_NOT_IN_SESSION", "A student does not belong in this lesson");
        }
        if (session.getStatus() != SessionStatus.HELD && distinct != expected.size()) {
            throw ApiException.badRequest("ATTENDANCE_INCOMPLETE", "The first save must contain every student");
        }
    }

    private void recordChange(CurrentUser user, ClassSession session, Attendance current, Map<String, ?> before,
            String reason) {
        if (reason == null && session.getDate().isBefore(BusinessTime.today())) {
            throw ApiException.badRequest("REASON_REQUIRED", "Give a reason for changing an earlier lesson");
        }
        Map<String, Object> after = new LinkedHashMap<>(snapshot(current));
        after.put("reason", reason == null ? "" : reason);
        audit.record(user, user.orgId(), CHANGED, "attendance", current.getId(), before, after);
    }

    private AttendanceSheet sheet(ClassSession session) {
        Map<UUID, Attendance> saved = saved(session);
        Map<UUID, AttendanceStatus> previous = previous(session);
        List<SheetRow> rows = expected(session, saved).values().stream()
                .sorted(Comparator.comparing(e -> e.getStudent().getFullName(), PersonNames.BY_GIVEN_NAME))
                .map(e -> row(e, saved.get(e.getId()), previous.get(e.getId()))).toList();
        return new AttendanceSheet(lessons.describe(session), session.getAttendanceVersion(), rows,
                history(session.getOrgId(), saved.values().stream().toList()));
    }

    private Map<UUID, Attendance> saved(ClassSession session) {
        return attendance.findByOrgIdAndSessionIdIn(session.getOrgId(), List.of(session.getId())).stream()
                .collect(Collectors.toMap(a -> a.getEnrollment().getId(), Function.identity()));
    }

    private Map<UUID, AttendanceStatus> previous(ClassSession session) {
        return sessions.findFirstByOrgIdAndStudyClassIdAndStatusAndStartsAtBeforeOrderByStartsAtDesc(
                        session.getOrgId(), session.getStudyClass().getId(), SessionStatus.HELD, session.getStartsAt())
                .map(last -> saved(last).values().stream()
                        .collect(Collectors.toMap(a -> a.getEnrollment().getId(), Attendance::getStatus)))
                .orElse(Map.of());
    }

    private static SheetRow row(Enrollment e, Attendance saved, AttendanceStatus previous) {
        return new SheetRow(e.getId(), e.getStudent().getId(), e.getStudent().getCode(), e.getStudent().getFullName(),
                saved == null ? null : saved.getStatus(), saved == null ? null : saved.getLateMinutes(),
                saved == null ? null : saved.getNote(), previous);
    }

    private List<AttendanceEdit> history(UUID orgId, List<Attendance> saved) {
        if (saved.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> names = saved.stream()
                .collect(Collectors.toMap(Attendance::getId, a -> a.getEnrollment().getStudent().getFullName()));
        List<AuditEvent> changes = auditEvents.findByOrgIdAndActionAndEntityIdInOrderByCreatedAtDesc(orgId, CHANGED,
                names.keySet());
        Map<UUID, String> editors = users.findAllById(changes.stream().map(AuditEvent::getActorUserId).distinct()
                .toList()).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return changes.stream().map(change -> {
            JsonNode after = mapper.readTree(change.getAfterData());
            return new AttendanceEdit(change.getCreatedAt(), editors.get(change.getActorUserId()),
                    names.get(change.getEntityId()), status(mapper.readTree(change.getBeforeData())), status(after),
                    after.path("reason").asString().isEmpty() ? null : after.path("reason").asString());
        }).toList();
    }

    private static AttendanceStatus status(JsonNode snapshot) {
        return AttendanceStatus.valueOf(snapshot.path("status").asString());
    }

    /** Lessons that took place, or still need attendance, in one month of a class. */
    public MonthlyAttendance month(CurrentUser user, UUID classId, YearMonth month) {
        classes.requireVisible(user, classId);
        Instant start = BusinessTime.startOf(month.atDay(1));
        Instant end = BusinessTime.startOf(month.plusMonths(1).atDay(1));
        List<ClassSession> found = sessions
                .findByOrgIdAndStudyClassIdAndStatusNotAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAt(
                        user.orgId(), classId, SessionStatus.CANCELLED, start, end);
        Map<UUID, List<Attendance>> saved = found.isEmpty() ? Map.of()
                : attendance.findByOrgIdAndSessionIdIn(user.orgId(), found.stream().map(ClassSession::getId).toList())
                        .stream().collect(Collectors.groupingBy(a -> a.getEnrollment().getId()));
        List<MonthlyRow> rows = enrollments
                .findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(user.orgId(), classId).stream()
                .filter(e -> saved.containsKey(e.getId()) || found.stream().anyMatch(s -> e.covers(s.getDate())))
                .sorted(Comparator.comparing(e -> e.getStudent().getFullName(), PersonNames.BY_GIVEN_NAME))
                .map(e -> monthlyRow(e, saved.getOrDefault(e.getId(), List.of()))).toList();
        return new MonthlyAttendance(month, WARN_BELOW_PERCENT, found.stream().map(s -> new MonthlyLesson(s.getId(),
                s.getDate(), s.getStatus(), s.getMakeupOf() == null ? null : s.getMakeupOf().getOriginalDate()))
                .toList(), rows);
    }

    /** A lesson and its make-up lesson count once, so making up an absence restores the percentage. */
    private static MonthlyRow monthlyRow(Enrollment e, List<Attendance> saved) {
        Map<UUID, Boolean> attended = new HashMap<>();
        Map<UUID, AttendanceStatus> statuses = new LinkedHashMap<>();
        for (Attendance a : saved) {
            ClassSession lesson = a.getSession().getMakeupOf() == null ? a.getSession() : a.getSession().getMakeupOf();
            attended.merge(lesson.getId(), a.getStatus().attended(), Boolean::logicalOr);
            statuses.put(a.getSession().getId(), a.getStatus());
        }
        int count = (int) attended.values().stream().filter(Boolean::booleanValue).count();
        return new MonthlyRow(e.getId(), e.getStudent().getId(), e.getStudent().getCode(), e.getStudent().getFullName(),
                statuses, count, attended.size(),
                attended.isEmpty() ? null : Math.round(count * 100f / attended.size()));
    }

    /** Attended lessons outside the enrollment would never be charged, so the dates are refused instead. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAttendanceInside(EnrollmentPeriodChanged event) {
        Enrollment e = event.enrollment();
        Instant start = BusinessTime.startOf(e.getStartDate());
        Instant end = e.getEndDate() == null ? BusinessTime.startOf(e.getStartDate().plusYears(100))
                : BusinessTime.startOf(e.getEndDate().plusDays(1));
        if (attendance.attendedOutside(e.getStudyClass().getOrgId(), e.getId(), start, end)) {
            throw ApiException.conflict("ATTENDED_OUTSIDE_PERIOD", "The student attended a lesson outside these dates");
        }
    }

    private static Map<String, Object> snapshot(Attendance a) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("studentName", a.getEnrollment().getStudent().getFullName());
        data.put("sessionDate", a.getSession().getDate().toString());
        data.put("status", a.getStatus().name());
        data.put("lateMinutes", a.getLateMinutes());
        data.put("note", Objects.requireNonNullElse(a.getNote(), ""));
        return data;
    }

    private static Map<String, ?> counts(List<AttendanceRecord> records) {
        Map<AttendanceStatus, Long> counts = new EnumMap<>(AttendanceStatus.class);
        records.forEach(r -> counts.merge(r.status(), 1L, Long::sum));
        return counts.entrySet().stream().collect(Collectors.toMap(e -> e.getKey().name(), Map.Entry::getValue));
    }
}
