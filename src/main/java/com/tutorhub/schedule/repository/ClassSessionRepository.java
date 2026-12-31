package com.tutorhub.schedule.repository;

import com.tutorhub.schedule.entity.ClassSession;
import com.tutorhub.schedule.entity.SessionStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ClassSessionRepository extends JpaRepository<ClassSession, UUID> {

    @EntityGraph(attributePaths = {"studyClass", "teacher.user", "room", "makeupOf"})
    @Query("""
            select s from ClassSession s
            where s.orgId = :orgId and s.startsAt >= :from and s.startsAt < :to
            order by s.startsAt, s.createdAt""")
    List<ClassSession> findStarting(UUID orgId, Instant from, Instant to);

    @EntityGraph(attributePaths = {"studyClass", "teacher.user", "room", "makeupOf"})
    Optional<ClassSession> findByIdAndOrgId(UUID id, UUID orgId);

    /** Lets a caller lock the class before loading the lesson. */
    @Query("select s.studyClass.id from ClassSession s where s.id = :id and s.orgId = :orgId")
    Optional<UUID> findClassId(UUID id, UUID orgId);

    @EntityGraph(attributePaths = "makeupOf")
    List<ClassSession> findByOrgIdAndMakeupOfIdInOrderByStartsAt(UUID orgId, Collection<UUID> originalIds);

    /** Lessons a schedule planned for {@code day} or later, wherever they were moved to. */
    List<ClassSession> findByOrgIdAndScheduleIdAndOriginalDateGreaterThanEqual(UUID orgId, UUID scheduleId,
            LocalDate day);

    boolean existsByScheduleId(UUID scheduleId);

    List<ClassSession> findByOrgIdAndStudyClassIdAndStatusAndStartsAtAfter(UUID orgId, UUID classId,
            SessionStatus status, Instant after);

    /** The last lesson of a class that was held before the given moment. */
    Optional<ClassSession> findFirstByOrgIdAndStudyClassIdAndStatusAndStartsAtBeforeOrderByStartsAtDesc(UUID orgId,
            UUID classId, SessionStatus status, Instant before);

    @EntityGraph(attributePaths = "makeupOf")
    List<ClassSession> findByOrgIdAndStudyClassIdAndStatusNotAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAt(
            UUID orgId, UUID classId, SessionStatus status, Instant from, Instant to);

    /** Everything that occupies a teacher, a room or a class in the period; cancelled lessons occupy nothing. */
    @Query("""
            select s.id as id, s.studyClass.id as classId, s.studyClass.name as className,
                   s.teacher.id as teacherId, r.id as roomId, s.startsAt as startsAt, s.endsAt as endsAt
            from ClassSession s left join s.room r
            where s.orgId = :orgId and s.startsAt < :to and s.endsAt > :from
              and s.status <> com.tutorhub.schedule.entity.SessionStatus.CANCELLED
            order by s.startsAt""")
    List<Occupied> findOccupied(UUID orgId, Instant from, Instant to);

    interface Occupied {

        UUID getId();

        UUID getClassId();

        String getClassName();

        UUID getTeacherId();

        UUID getRoomId();

        Instant getStartsAt();

        Instant getEndsAt();
    }
}
