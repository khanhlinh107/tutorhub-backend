package com.tutorhub.schedule.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.schedule.dto.ScheduleDtos.CreateScheduleRequest;
import com.tutorhub.schedule.dto.ScheduleDtos.RoomRef;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleChange;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleOptions;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleResponse;
import com.tutorhub.schedule.dto.ScheduleDtos.ScheduleResult;
import com.tutorhub.schedule.dto.ScheduleDtos.TeacherRef;
import com.tutorhub.schedule.dto.ScheduleDtos.UpdateScheduleRequest;
import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.Schedule;
import com.tutorhub.schedule.entity.SessionStatus;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.schedule.repository.ScheduleRepository;
import com.tutorhub.schedule.service.Timetable.Booking;
import com.tutorhub.schedule.service.Timetable.Period;
import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.service.ClassClosed;
import com.tutorhub.studyclass.service.ClassService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Weekly schedules. Creating one also creates its lessons, so every later screen only reads lessons. Changing one
 * replaces the lessons that have not been held; held lessons and make-up links are history and stay.
 */
@Service
@Transactional(readOnly = true)
public class ScheduleService {

    /** A schedule covers at most one school year, which also limits how many lessons one request creates. */
    private static final int MAX_YEARS = 1;

    private final ScheduleRepository schedules;
    private final ClassSessionRepository sessions;
    private final ClassService classes;
    private final Timetable timetable;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public ScheduleService(ScheduleRepository schedules, ClassSessionRepository sessions, ClassService classes,
            Timetable timetable, AuditService audit, ApplicationEventPublisher events) {
        this.schedules = schedules;
        this.sessions = sessions;
        this.classes = classes;
        this.timetable = timetable;
        this.audit = audit;
        this.events = events;
    }

    public List<ScheduleResponse> list(CurrentUser user, UUID classId) {
        classes.requireVisible(user, classId);
        return schedules.findByOrgIdAndStudyClassIdAndEffectiveToGreaterThanEqualOrderByDayOfWeekAscStartTimeAsc(
                user.orgId(), classId, BusinessTime.today()).stream().map(ScheduleResponse::of).toList();
    }

    public ScheduleOptions options(CurrentUser user, UUID classId) {
        classes.requireVisible(user, classId);
        return new ScheduleOptions(timetable.teachersFor(user.orgId(), classId).stream().map(TeacherRef::of).toList(),
                timetable.rooms(user.orgId()).stream().map(RoomRef::of).toList());
    }

    @Transactional
    public ScheduleResult create(CurrentUser user, UUID classId, CreateScheduleRequest request) {
        StudyClass studyClass = classes.lockVisible(user, classId);
        requireOpen(studyClass);
        requireValidTime(request.startTime(), request.endTime());
        requireValidPeriod(request.from(), request.to());
        Booking booking = timetable.book(user, studyClass, request.teacherId(), request.roomId());

        List<Schedule> created = request.daysOfWeek().stream().sorted()
                .map(day -> new Schedule(studyClass, booking.teacher(), booking.room(), day, request.startTime(),
                        request.endTime(), request.from(), request.to()))
                .filter(s -> !dates(s).isEmpty()).toList();
        if (created.isEmpty()) {
            throw ApiException.badRequest("SCHEDULE_HAS_NO_SESSION", "No lesson falls in this period");
        }
        int lessons = generate(user, booking, created, Set.of());
        created.forEach(s -> audit.record(user, user.orgId(), "SCHEDULE_CREATED", "schedule", s.getId(), null,
                snapshot(s)));
        return new ScheduleResult(created.stream().map(ScheduleResponse::of).toList(), lessons, 0, 0);
    }

    @Transactional
    public ScheduleResult update(CurrentUser user, UUID id, UpdateScheduleRequest request) {
        UUID classId = schedules.findClassId(id, user.orgId()).orElseThrow(ScheduleService::notFound);
        StudyClass studyClass = lockSchedule(user, classId);
        Schedule old = schedules.findByIdAndOrgId(id, user.orgId()).orElseThrow(ScheduleService::notFound);
        if (request.from().isAfter(old.getEffectiveTo())) {
            throw ApiException.conflict("SCHEDULE_ENDED", "The schedule ends before this day");
        }
        LocalDate from = request.from().isBefore(old.getEffectiveFrom()) ? old.getEffectiveFrom() : request.from();
        Map<String, ?> before = snapshot(old);

        Schedule replacement = null;
        Booking booking = null;
        if (request.change() != null) {
            requireOpen(studyClass);
            ScheduleChange change = request.change();
            requireValidTime(change.startTime(), change.endTime());
            booking = timetable.book(user, studyClass, change.teacherId(), change.roomId());
            replacement = new Schedule(studyClass, booking.teacher(), booking.room(), change.dayOfWeek(),
                    change.startTime(), change.endTime(), from, old.getEffectiveTo());
        }

        List<ClassSession> later = sessions.findByOrgIdAndScheduleIdAndOriginalDateGreaterThanEqual(user.orgId(), id,
                from);
        List<ClassSession> kept = kept(user.orgId(), old, later, replacement == null ? Set.of()
                : new HashSet<>(dates(replacement)));
        List<ClassSession> removed = later.stream().filter(s -> !kept.contains(s)).toList();
        events.publishEvent(new LessonPlanChanged(studyClass, plannedDays(removed)));
        sessions.deleteAll(removed);
        old.endBefore(from);
        sessions.flush(); // the overlap check below must not see the removed lessons

        int lessons = 0;
        if (replacement != null) {
            lessons = generate(user, booking, List.of(replacement),
                    kept.stream().map(ClassSession::getOriginalDate).collect(Collectors.toSet()));
        }
        audit.record(user, user.orgId(), replacement == null ? "SCHEDULE_ENDED" : "SCHEDULE_CHANGED", "schedule", id,
                before, snapshot(replacement == null ? old : replacement));
        if (!sessions.existsByScheduleId(id)) {
            schedules.delete(old); // it never produced a lesson that counts, so there is no history to keep
        }
        return new ScheduleResult(replacement == null ? List.of() : List.of(ScheduleResponse.of(replacement)),
                lessons, removed.size(), kept.size());
    }

    /**
     * Lessons that a change must not replace: held ones, ones with a make-up lesson, and ones that somebody moved,
     * reassigned or cancelled on a day the new schedule still covers (a cancelled holiday stays cancelled).
     */
    private List<ClassSession> kept(UUID orgId, Schedule schedule, List<ClassSession> later, Set<LocalDate> newDates) {
        Set<UUID> madeUp = later.isEmpty() ? Set.of() : sessions.findByOrgIdAndMakeupOfIdInOrderByStartsAt(orgId,
                later.stream().map(ClassSession::getId).toList()).stream()
                .map(s -> s.getMakeupOf().getId()).collect(Collectors.toSet());
        return later.stream().filter(s -> s.getStatus() == SessionStatus.HELD || madeUp.contains(s.getId())
                || newDates.contains(s.getOriginalDate()) && isException(s, schedule)).toList();
    }

    private static boolean isException(ClassSession session, Schedule schedule) {
        return session.getStatus() == SessionStatus.CANCELLED
                || !session.getDate().equals(session.getOriginalDate())
                || !session.getStartTime().equals(schedule.getStartTime())
                || !session.getEndTime().equals(schedule.getEndTime())
                || !session.getTeacher().getId().equals(schedule.getTeacher().getId())
                || !Objects.equals(roomId(session), schedule.getRoom() == null ? null : schedule.getRoom().getId());
    }

    private static UUID roomId(ClassSession session) {
        return session.getRoom() == null ? null : session.getRoom().getId();
    }

    /** Saves the schedules with one lesson per date, after checking that all of them are free. */
    private int generate(CurrentUser user, Booking booking, List<Schedule> created, Set<LocalDate> skipped) {
        List<ClassSession> lessons = new ArrayList<>();
        for (Schedule schedule : created) {
            dates(schedule).stream().filter(date -> !skipped.contains(date))
                    .forEach(date -> lessons.add(ClassSession.ofSchedule(schedule, date)));
        }
        StudyClass studyClass = created.getFirst().getStudyClass();
        events.publishEvent(new LessonPlanChanged(studyClass, plannedDays(lessons)));
        timetable.requireFree(user, studyClass, booking,
                lessons.stream().map(s -> new Period(s.getStartsAt(), s.getEndsAt())).toList(), null);
        schedules.saveAll(created);
        sessions.saveAll(lessons);
        return lessons.size();
    }

    private static List<LocalDate> plannedDays(List<ClassSession> lessons) {
        return lessons.stream().map(ClassSession::getOriginalDate).toList();
    }

    private static List<LocalDate> dates(Schedule s) {
        LocalDate first = s.getEffectiveFrom().with(TemporalAdjusters.nextOrSame(s.getDayOfWeek()));
        return first.isAfter(s.getEffectiveTo()) ? List.of()
                : first.datesUntil(s.getEffectiveTo().plusDays(1), java.time.Period.ofWeeks(1)).toList();
    }

    /** Closing a class cancels what has not started; earlier lessons without attendance still need it. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelLater(ClassClosed event) {
        CurrentUser user = event.user();
        UUID classId = event.studyClass().getId();
        List<ClassSession> later = sessions.findByOrgIdAndStudyClassIdAndStatusAndStartsAtAfter(user.orgId(), classId,
                SessionStatus.SCHEDULED, Instant.now());
        later.forEach(s -> s.cancel("Lớp đã đóng"));
        LocalDate tomorrow = BusinessTime.today().plusDays(1);
        schedules.findByOrgIdAndStudyClassIdAndEffectiveToGreaterThanEqualOrderByDayOfWeekAscStartTimeAsc(
                user.orgId(), classId, tomorrow).forEach(s -> s.endBefore(tomorrow));
        if (!later.isEmpty()) {
            audit.record(user, user.orgId(), "CLASS_SESSIONS_CANCELLED", "class", classId, null,
                    Map.of("count", later.size()));
        }
    }

    private StudyClass lockSchedule(CurrentUser user, UUID classId) {
        try {
            return classes.lockVisible(user, classId);
        } catch (NotFoundException ex) {
            throw notFound(); // the caller asked for a schedule, not for a class
        }
    }

    static void requireOpen(StudyClass studyClass) {
        if (studyClass.getStatus() == ClassStatus.CLOSED) {
            throw ApiException.conflict("CLASS_CLOSED", "The class is closed");
        }
    }

    static void requireValidTime(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("INVALID_SESSION_TIME", "The end time must be after the start time");
        }
    }

    private static void requireValidPeriod(LocalDate from, LocalDate to) {
        LocalDate today = BusinessTime.today();
        if (to.isBefore(from) || to.isAfter(from.plusYears(MAX_YEARS))
                || from.isBefore(today.minusYears(MAX_YEARS)) || from.isAfter(today.plusYears(MAX_YEARS))) {
            throw ApiException.badRequest("INVALID_SCHEDULE_PERIOD",
                    "The schedule must cover at most one year and start within a year of today");
        }
    }

    private static Map<String, ?> snapshot(Schedule s) {
        return Map.of("classId", s.getStudyClass().getId(), "dayOfWeek", s.getDayOfWeek(),
                "time", s.getStartTime() + "-" + s.getEndTime(), "from", s.getEffectiveFrom().toString(),
                "to", s.getEffectiveTo().toString(), "teacher", s.getTeacher().getUser().getFullName(),
                "room", s.getRoom() == null ? "" : s.getRoom().getName());
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Schedule not found");
    }
}
