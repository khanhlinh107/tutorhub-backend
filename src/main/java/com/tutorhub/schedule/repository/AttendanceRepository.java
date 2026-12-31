package com.tutorhub.schedule.repository;

import com.tutorhub.schedule.entity.Attendance;
import com.tutorhub.schedule.entity.AttendanceStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {

    @EntityGraph(attributePaths = {"enrollment.student", "session"})
    List<Attendance> findByOrgIdAndSessionIdIn(UUID orgId, Collection<UUID> sessionIds);

    List<Attendance> findByOrgIdAndSessionIdInAndEnrollmentIdIn(UUID orgId, Collection<UUID> sessionIds,
            Collection<UUID> enrollmentIds);

    /** Attendance of some enrollments, for lessons that started in a period. */
    @EntityGraph(attributePaths = "session")
    @Query("""
            select a from Attendance a
            where a.orgId = :orgId and a.enrollment.id in :enrollmentIds
              and a.session.startsAt >= :from and a.session.startsAt < :to""")
    List<Attendance> findOfPeriod(UUID orgId, Collection<UUID> enrollmentIds, Instant from, Instant to);

    /** Only the statuses, because tuition reads a month of every class at once. */
    @Query("""
            select a.session.id as sessionId, a.enrollment.id as enrollmentId, a.status as status from Attendance a
            where a.orgId = :orgId and a.session.id in :sessionIds""")
    List<Mark> findMarks(UUID orgId, Collection<UUID> sessionIds);

    /** Attendance of the lesson itself and of every lesson that makes it up. */
    @EntityGraph(attributePaths = "session")
    @Query("""
            select a from Attendance a
            where a.orgId = :orgId and (a.session.id = :originalId or a.session.makeupOf.id = :originalId)""")
    List<Attendance> findOfLessonAndMakeups(UUID orgId, UUID originalId);

    /** Lessons this student attended that a new enrollment period would no longer cover. */
    @Query("""
            select count(a) > 0 from Attendance a
            where a.orgId = :orgId and a.enrollment.id = :enrollmentId and a.status in (
                  com.tutorhub.schedule.entity.AttendanceStatus.PRESENT,
                  com.tutorhub.schedule.entity.AttendanceStatus.LATE)
              and (a.session.startsAt < :start or a.session.startsAt >= :end)""")
    boolean attendedOutside(UUID orgId, UUID enrollmentId, Instant start, Instant end);

    interface Mark {

        UUID getSessionId();

        UUID getEnrollmentId();

        AttendanceStatus getStatus();
    }
}
