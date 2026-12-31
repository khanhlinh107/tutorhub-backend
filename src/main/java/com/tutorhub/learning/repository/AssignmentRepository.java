package com.tutorhub.learning.repository;

import com.tutorhub.learning.entity.Assignment;
import com.tutorhub.learning.entity.AssignmentStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    @EntityGraph(attributePaths = "studyClass")
    Page<Assignment> findByOrgIdAndStudyClassIdInAndStatus(UUID orgId, Collection<UUID> classIds,
            AssignmentStatus status, Pageable page);

    @Query("""
            select a.status as status, count(a) as assignments from Assignment a
            where a.orgId = :orgId and a.studyClass.id in :classIds group by a.status""")
    List<StatusCount> countByStatus(UUID orgId, Collection<UUID> classIds);

    @EntityGraph(attributePaths = "studyClass")
    List<Assignment> findByOrgIdAndStudyClassIdInAndStatusNot(UUID orgId, Collection<UUID> classIds,
            AssignmentStatus status);

    @EntityGraph(attributePaths = "studyClass")
    Optional<Assignment> findByIdAndOrgId(UUID id, UUID orgId);

    /** Every change of an assignment, its submissions and grades locks this row first. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Assignment> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    interface StatusCount {

        AssignmentStatus getStatus();

        long getAssignments();
    }
}
