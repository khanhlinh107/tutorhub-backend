package com.tutorhub.schedule.repository;

import com.tutorhub.schedule.entity.Schedule;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ScheduleRepository extends JpaRepository<Schedule, UUID> {

    /** Schedules of a class that still run on or after {@code day}. */
    @EntityGraph(attributePaths = {"teacher.user", "room"})
    List<Schedule> findByOrgIdAndStudyClassIdAndEffectiveToGreaterThanEqualOrderByDayOfWeekAscStartTimeAsc(
            UUID orgId, UUID classId, LocalDate day);

    Optional<Schedule> findByIdAndOrgId(UUID id, UUID orgId);

    /** Lets a caller lock the class before loading the schedule. */
    @Query("select s.studyClass.id from Schedule s where s.id = :id and s.orgId = :orgId")
    Optional<UUID> findClassId(UUID id, UUID orgId);
}
