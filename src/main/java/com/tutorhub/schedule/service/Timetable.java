package com.tutorhub.schedule.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.room.entity.Room;
import com.tutorhub.room.entity.RoomStatus;
import com.tutorhub.room.repository.RoomRepository;
import com.tutorhub.schedule.dto.ScheduleDtos.Conflict;
import com.tutorhub.schedule.dto.ScheduleDtos.ConflictDetails;
import com.tutorhub.schedule.dto.ScheduleDtos.ConflictKind;
import com.tutorhub.schedule.dto.ScheduleDtos.RoomRef;
import com.tutorhub.schedule.dto.ScheduleDtos.TeacherRef;
import com.tutorhub.schedule.repository.ClassSessionRepository;
import com.tutorhub.schedule.repository.ClassSessionRepository.Occupied;
import com.tutorhub.studyclass.entity.ClassTeacher;
import com.tutorhub.studyclass.entity.StudyClass;
import com.tutorhub.studyclass.repository.ClassTeacherRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides who teaches a lesson and where, and refuses lessons that overlap. Callers lock the class first;
 * {@link #book} then locks the teacher and the room, so two requests cannot take the same hour.
 */
@Component
@Transactional(readOnly = true, noRollbackFor = ApiException.class)
public class Timetable {

    /** Teacher and room of a lesson, both locked until the transaction ends. */
    record Booking(Membership teacher, Room room) {
    }

    record Period(Instant start, Instant end) {

        static Period of(LocalDate date, LocalTime from, LocalTime to) {
            return new Period(BusinessTime.at(date, from), BusinessTime.at(date, to));
        }

        boolean overlaps(Occupied other) {
            return start.isBefore(other.getEndsAt()) && other.getStartsAt().isBefore(end);
        }
    }

    private final MembershipRepository memberships;
    private final ClassTeacherRepository classTeachers;
    private final RoomRepository rooms;
    private final ClassSessionRepository sessions;
    private final OrganizationService organizations;
    private final PlanService plans;

    public Timetable(MembershipRepository memberships, ClassTeacherRepository classTeachers, RoomRepository rooms,
            ClassSessionRepository sessions, OrganizationService organizations, PlanService plans) {
        this.memberships = memberships;
        this.classTeachers = classTeachers;
        this.rooms = rooms;
        this.sessions = sessions;
        this.organizations = organizations;
        this.plans = plans;
    }

    /** The owner and the teachers assigned to the class. Only centers have other teachers. */
    public List<Membership> teachersFor(UUID orgId, UUID classId) {
        List<Membership> found = new ArrayList<>();
        if (plans.hasCenterFeature(organizations.getEntity(orgId), Feature.MULTI_TEACHER)) {
            classTeachers.findByOrgIdAndStudyClassIdInAndActiveMarkerTrueOrderByCreatedAt(orgId, List.of(classId))
                    .stream().map(ClassTeacher::getMembership)
                    .filter(m -> m.getRole() == Role.TEACHER && m.getStatus() == AccessStatus.ACTIVE)
                    .forEach(found::add);
        }
        found.add(owner(orgId));
        return found;
    }

    public List<Room> rooms(UUID orgId) {
        return plans.hasCenterFeature(organizations.getEntity(orgId), Feature.ROOMS)
                ? rooms.findByOrgIdOrderByName(orgId).stream().filter(r -> r.getStatus() == RoomStatus.ACTIVE).toList()
                : List.of();
    }

    /** @param teacherId null picks the caller when they are a teacher, else the class's only teacher or the owner */
    @Transactional(propagation = Propagation.MANDATORY)
    public Booking book(CurrentUser user, StudyClass studyClass, UUID teacherId, UUID roomId) {
        return new Booking(lockTeacher(user, studyClass, teacherId), roomId == null ? null : lockRoom(user, roomId));
    }

    private Membership lockTeacher(CurrentUser user, StudyClass studyClass, UUID teacherId) {
        List<Membership> allowed = teachersFor(user.orgId(), studyClass.getId());
        UUID chosen = teacherId != null ? teacherId : defaultTeacher(user, allowed);
        Membership teacher = memberships.findForUpdateByIdAndOrganizationIdAndRoleIn(chosen, user.orgId(),
                Set.of(Role.OWNER, Role.TEACHER)).orElseThrow(() -> new NotFoundException("Teacher not found"));
        if (teacher.getStatus() != AccessStatus.ACTIVE) {
            throw ApiException.conflict("TEACHER_LOCKED", "Unlock the teacher first");
        }
        if (allowed.stream().noneMatch(m -> m.getId().equals(chosen))) {
            throw ApiException.conflict("TEACHER_NOT_ASSIGNED", "Assign the teacher to the class first");
        }
        return teacher;
    }

    private static UUID defaultTeacher(CurrentUser user, List<Membership> allowed) {
        if (user.role() == Role.TEACHER) {
            return user.membershipId();
        }
        // The owner is always last, so with exactly one assigned teacher the list has two entries.
        return (allowed.size() == 2 ? allowed.getFirst() : allowed.getLast()).getId();
    }

    private Room lockRoom(CurrentUser user, UUID roomId) {
        Organization org = organizations.getEntity(user.orgId());
        plans.requireCenterFeature(org, Feature.ROOMS);
        Room room = rooms.findForUpdateByIdAndOrgId(roomId, user.orgId())
                .orElseThrow(() -> new NotFoundException("Room not found"));
        if (room.getStatus() != RoomStatus.ACTIVE) {
            throw ApiException.conflict("ROOM_ARCHIVED", "Restore the room first");
        }
        return room;
    }

    private Membership owner(UUID orgId) {
        return memberships.findByOrganizationIdAndRoleOrderByCreatedAt(orgId, Role.OWNER).stream()
                .filter(m -> m.getStatus() == AccessStatus.ACTIVE).findFirst()
                .orElseThrow(() -> new NotFoundException("Owner not found"));
    }

    /** @param ignored the lesson that is being moved, which cannot overlap itself */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireFree(CurrentUser user, StudyClass studyClass, Booking booking, List<Period> periods,
            UUID ignored) {
        if (periods.isEmpty()) {
            return;
        }
        Instant from = periods.stream().map(Period::start).min(Comparator.naturalOrder()).orElseThrow();
        Instant to = periods.stream().map(Period::end).max(Comparator.naturalOrder()).orElseThrow();
        List<Occupied> overlapping = sessions.findOccupied(user.orgId(), from, to).stream()
                .filter(o -> !o.getId().equals(ignored) && periods.stream().anyMatch(p -> p.overlaps(o))).toList();

        Predicate<UUID> visible = visibleClasses(user);
        Map<Conflict, Integer> counts = new LinkedHashMap<>();
        for (Occupied o : overlapping) {
            String className = visible.test(o.getClassId()) ? o.getClassName() : null;
            if (o.getClassId().equals(studyClass.getId())) {
                count(counts, o, ConflictKind.CLASS, studyClass.getName(), className);
                continue; // the class itself is busy, so its teacher and room say nothing new
            }
            if (o.getTeacherId().equals(booking.teacher().getId())) {
                count(counts, o, ConflictKind.TEACHER, booking.teacher().getUser().getFullName(), className);
            }
            if (booking.room() != null && booking.room().getId().equals(o.getRoomId())) {
                count(counts, o, ConflictKind.ROOM, booking.room().getName(), className);
            }
        }
        if (!counts.isEmpty()) {
            throw ApiException.conflict("SCHEDULE_CONFLICT", "The teacher, the room or the class is busy at that time",
                    details(user.orgId(), studyClass.getId(), overlapping, counts));
        }
    }

    private Predicate<UUID> visibleClasses(CurrentUser user) {
        if (user.role() == Role.OWNER) {
            return id -> true;
        }
        Set<UUID> ids = classTeachers.findVisibleClassIds(user.orgId(), user.membershipId());
        return ids::contains;
    }

    /** Weekly repeats share everything but the date, so they are counted under the first one. */
    private static void count(Map<Conflict, Integer> counts, Occupied o, ConflictKind kind, String name,
            String className) {
        LocalDate date = BusinessTime.dateOf(o.getStartsAt());
        LocalTime start = BusinessTime.timeOf(o.getStartsAt());
        LocalTime end = BusinessTime.timeOf(o.getEndsAt());
        DayOfWeek day = date.getDayOfWeek();
        Conflict key = counts.keySet().stream()
                .filter(c -> c.kind() == kind && c.dayOfWeek() == day && c.startTime().equals(start)
                        && c.endTime().equals(end) && Objects.equals(c.className(), className))
                .findFirst().orElseGet(() -> new Conflict(kind, name, className, day, start, end, date, 0));
        counts.merge(key, 1, Integer::sum);
    }

    private ConflictDetails details(UUID orgId, UUID classId, List<Occupied> overlapping,
            Map<Conflict, Integer> counts) {
        Set<ConflictKind> kinds = counts.keySet().stream().map(Conflict::kind).collect(Collectors.toSet());
        List<Conflict> conflicts = counts.entrySet().stream().map(e -> e.getKey().times(e.getValue())).toList();
        return new ConflictDetails(conflicts,
                kinds.contains(ConflictKind.ROOM)
                        ? free(rooms(orgId), Room::getId, overlapping, Occupied::getRoomId).map(RoomRef::of).toList()
                        : List.of(),
                kinds.contains(ConflictKind.TEACHER)
                        ? free(teachersFor(orgId, classId), Membership::getId, overlapping, Occupied::getTeacherId)
                                .map(TeacherRef::of).toList()
                        : List.of());
    }

    private static <T> Stream<T> free(List<T> candidates, Function<T, UUID> id,
            Collection<Occupied> overlapping, Function<Occupied, UUID> occupiedId) {
        Set<UUID> busy = overlapping.stream().map(occupiedId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return candidates.stream().filter(c -> !busy.contains(id.apply(c)));
    }
}
