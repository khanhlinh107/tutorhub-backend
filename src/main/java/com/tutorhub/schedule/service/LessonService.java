package com.tutorhub.schedule.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.schedule.dto.ScheduleDtos.SessionResponse;
import com.tutorhub.schedule.dto.ScheduleDtos.Slot;
import com.tutorhub.schedule.dto.ScheduleDtos.UpdateSessionRequest;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.schedule.service.Timetable.Booking;
import com.tutorhub.schedule.service.Timetable.Period;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.ClassTeacherRepository;
import com.tutorhub.studyclass.service.ClassService;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Single lessons: the calendar, extra lessons, moving, cancelling and make-up lessons. */
@Service
@Transactional(readOnly = true)
public class LessonService {

    /** Long enough for a month view that starts and ends with full weeks. */
    private static final int MAX_DAYS = 62;
    private static final int MAX_YEARS = 1;

    private final ClassSessionRepository sessions;
    private final ClassTeacherRepository classTeachers;
    private final ClassService classes;
    private final Timetable timetable;
    private final Roster roster;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public LessonService(ClassSessionRepository sessions, ClassTeacherRepository classTeachers, ClassService classes,
            Timetable timetable, Roster roster, AuditService audit, ApplicationEventPublisher events) {
        this.sessions = sessions;
        this.classTeachers = classTeachers;
        this.classes = classes;
        this.timetable = timetable;
        this.roster = roster;
        this.audit = audit;
        this.events = events;
    }

    /** Both dates are inclusive. A teacher gets the lessons of every class they are assigned to. */
    public List<SessionResponse> list(CurrentUser user, LocalDate from, LocalDate to, UUID classId) {
        requireValidRange(from, to);
        if (classId != null) {
            classes.requireVisible(user, classId);
        }
        Set<UUID> visible = user.role() == Role.OWNER ? null
                : classTeachers.findVisibleClassIds(user.orgId(), user.membershipId());
        List<ClassSession> found = sessions.findStarting(user.orgId(), BusinessTime.startOf(from),
                BusinessTime.startOf(to.plusDays(1))).stream()
                .filter(s -> classId == null || s.getStudyClass().getId().equals(classId))
                .filter(s -> visible == null || visible.contains(s.getStudyClass().getId())).toList();
        return describe(user.orgId(), found);
    }

    static void requireValidRange(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to);
        if (days < 0 || days >= MAX_DAYS) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "The range must be 1 to " + MAX_DAYS + " days");
        }
    }

    public SessionResponse get(CurrentUser user, UUID id) {
        return describe(requireVisible(user, id));
    }

    /** The lesson if the caller may open its class; otherwise 404. */
    public ClassSession requireVisible(CurrentUser user, UUID id) {
        ClassSession session = sessions.findByIdAndOrgId(id, user.orgId()).orElseThrow(LessonService::notFound);
        requireVisibleClass(() -> classes.requireVisible(user, session.getStudyClass().getId()));
        return session;
    }

    /** Locks the class first and loads the lesson afterwards, so its status stays true until the transaction ends. */
    @Transactional
    public ClassSession lockVisible(CurrentUser user, UUID id) {
        UUID classId = sessions.findClassId(id, user.orgId()).orElseThrow(LessonService::notFound);
        requireVisibleClass(() -> classes.lockVisible(user, classId));
        return sessions.findByIdAndOrgId(id, user.orgId()).orElseThrow(LessonService::notFound);
    }

    private static void requireVisibleClass(Runnable check) {
        try {
            check.run();
        } catch (NotFoundException ex) {
            throw notFound(); // the caller asked for a lesson, not for a class
        }
    }

    @Transactional
    public SessionResponse add(CurrentUser user, UUID classId, Slot slot) {
        StudyClass studyClass = classes.lockVisible(user, classId);
        ScheduleService.requireOpen(studyClass);
        Booking booking = bookFree(user, studyClass, slot, null);
        events.publishEvent(new LessonPlanChanged(studyClass, List.of(slot.date())));
        ClassSession created = sessions.save(ClassSession.extra(studyClass, booking.teacher(), booking.room(),
                slot.date(), slot.startTime(), slot.endTime()));
        audit.record(user, user.orgId(), "SESSION_ADDED", "class_session", created.getId(), null, snapshot(created));
        return describe(created);
    }

    @Transactional
    public SessionResponse update(CurrentUser user, UUID id, UpdateSessionRequest request) {
        if ((request.slot() == null) == (request.status() == null) || request.status() == SessionStatus.HELD) {
            throw ApiException.badRequest("INVALID_SESSION_CHANGE", "Send either slot or status");
        }
        ClassSession session = lockVisible(user, id);
        if (session.getStatus() == SessionStatus.HELD) {
            throw ApiException.conflict("SESSION_HELD", "The attendance of this lesson has been saved");
        }
        Map<String, ?> before = snapshot(session);
        String action;
        if (request.slot() != null) {
            move(user, session, request.slot());
            action = "SESSION_MOVED";
        } else if (request.status() == SessionStatus.CANCELLED) {
            requireNotCancelled(session);
            session.cancel(request.reason() == null || request.reason().isBlank() ? null : request.reason().strip());
            action = "SESSION_CANCELLED";
        } else {
            restore(user, session);
            action = "SESSION_RESTORED";
        }
        audit.record(user, user.orgId(), action, "class_session", id, before, snapshot(session));
        return describe(session);
    }

    private void move(CurrentUser user, ClassSession session, Slot slot) {
        requireNotCancelled(session);
        ScheduleService.requireOpen(session.getStudyClass());
        Booking booking = bookFree(user, session.getStudyClass(), slot, session.getId());
        session.moveTo(booking.teacher(), booking.room(), slot.date(), slot.startTime(), slot.endTime());
    }

    private void restore(CurrentUser user, ClassSession session) {
        if (session.getStatus() != SessionStatus.CANCELLED) {
            throw ApiException.conflict("SESSION_NOT_CANCELLED", "The lesson is not cancelled");
        }
        ScheduleService.requireOpen(session.getStudyClass());
        requireNoMakeup(session);
        bookFree(user, session.getStudyClass(), new Slot(session.getDate(), session.getStartTime(),
                session.getEndTime(), session.getTeacher().getId(),
                session.getRoom() == null ? null : session.getRoom().getId()), session.getId());
        session.restore();
    }

    /** A make-up lesson belongs to the original lesson, which is what tuition counts. */
    @Transactional
    public SessionResponse addMakeup(CurrentUser user, UUID originalId, Slot slot) {
        ClassSession original = lockVisible(user, originalId);
        ScheduleService.requireOpen(original.getStudyClass());
        if (original.getMakeupOf() != null) {
            throw ApiException.conflict("MAKEUP_OF_MAKEUP", "Add the make-up lesson to the original lesson");
        }
        requireMakeupNeeded(original);
        Booking booking = bookFree(user, original.getStudyClass(), slot, null);
        ClassSession created = sessions.save(ClassSession.makeup(original, booking.teacher(), booking.room(),
                slot.date(), slot.startTime(), slot.endTime()));
        audit.record(user, user.orgId(), "MAKEUP_ADDED", "class_session", created.getId(), null, snapshot(created));
        return describe(created);
    }

    /**
     * One make-up lesson at a time. After it was held, another one is possible while somebody still has to make up
     * the original lesson.
     */
    private void requireMakeupNeeded(ClassSession original) {
        List<ClassSession> makeups = makeups(original);
        if (makeups.stream().anyMatch(m -> m.getStatus() == SessionStatus.SCHEDULED)) {
            throw makeupExists();
        }
        // A class without students may still plan the make-up lesson of a cancelled one
        boolean first = original.getStatus() == SessionStatus.CANCELLED && makeups.isEmpty();
        if (original.getStatus() == SessionStatus.SCHEDULED || !first && !roster.needsMakeup(original)) {
            throw ApiException.conflict("MAKEUP_NOT_NEEDED",
                    "Only a cancelled lesson, or students absent with permission, need a make-up lesson");
        }
    }

    private void requireNoMakeup(ClassSession original) {
        if (!makeups(original).isEmpty()) {
            throw makeupExists();
        }
    }

    private List<ClassSession> makeups(ClassSession original) {
        return sessions.findByOrgIdAndMakeupOfIdInOrderByStartsAt(original.getOrgId(), List.of(original.getId()))
                .stream().filter(m -> m.getStatus() != SessionStatus.CANCELLED).toList();
    }

    private static ApiException makeupExists() {
        return ApiException.conflict("MAKEUP_EXISTS", "This lesson already has a make-up lesson");
    }

    private Booking bookFree(CurrentUser user, StudyClass studyClass, Slot slot, UUID ignored) {
        ScheduleService.requireValidTime(slot.startTime(), slot.endTime());
        LocalDate today = BusinessTime.today();
        if (slot.date().isBefore(today.minusYears(MAX_YEARS)) || slot.date().isAfter(today.plusYears(MAX_YEARS))) {
            throw ApiException.badRequest("INVALID_SESSION_DATE", "The day must be within a year of today");
        }
        Booking booking = timetable.book(user, studyClass, slot.teacherId(), slot.roomId());
        timetable.requireFree(user, studyClass, booking,
                List.of(Period.of(slot.date(), slot.startTime(), slot.endTime())), ignored);
        return booking;
    }

    private static void requireNotCancelled(ClassSession session) {
        if (session.getStatus() == SessionStatus.CANCELLED) {
            throw ApiException.conflict("SESSION_CANCELLED", "The lesson is cancelled");
        }
    }

    SessionResponse describe(ClassSession session) {
        return describe(session.getOrgId(), List.of(session)).getFirst();
    }

    private List<SessionResponse> describe(UUID orgId, List<ClassSession> found) {
        Map<UUID, List<ClassSession>> makeups = found.isEmpty() ? Map.of()
                : sessions.findByOrgIdAndMakeupOfIdInOrderByStartsAt(orgId,
                        found.stream().map(ClassSession::getId).toList()).stream()
                        .collect(Collectors.groupingBy(m -> m.getMakeupOf().getId()));
        return found.stream().map(s -> SessionResponse.of(s, makeups.getOrDefault(s.getId(), List.of()))).toList();
    }

    private static Map<String, ?> snapshot(ClassSession s) {
        return Map.of("classId", s.getStudyClass().getId(), "date", s.getDate().toString(),
                "time", s.getStartTime() + "-" + s.getEndTime(), "teacher", s.getTeacher().getUser().getFullName(),
                "room", s.getRoom() == null ? "" : s.getRoom().getName(), "status", s.getStatus(),
                "reason", s.getCancelReason() == null ? "" : s.getCancelReason(),
                "makeupOf", s.getMakeupOf() == null ? "" : s.getMakeupOf().getId().toString());
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Lesson not found");
    }
}
