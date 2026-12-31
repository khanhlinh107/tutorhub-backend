package com.tutorhub.learning.repository;

import com.tutorhub.learning.entity.Submission;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SubmissionRepository extends JpaRepository<Submission, UUID> {

    @EntityGraph(attributePaths = {"assignment.studyClass", "enrollment.student"})
    Optional<Submission> findByIdAndOrgId(UUID id, UUID orgId);

    /** Lets a caller lock the assignment before loading the submission. */
    @Query("select s.assignment.id from Submission s where s.id = :id and s.orgId = :orgId")
    Optional<UUID> findAssignmentId(UUID id, UUID orgId);

    @EntityGraph(attributePaths = "enrollment.student")
    List<Submission> findByOrgIdAndAssignmentId(UUID orgId, UUID assignmentId);

    /** Everything one student handed in, also in classes they have left. */
    @EntityGraph(attributePaths = "assignment.studyClass")
    List<Submission> findByOrgIdAndEnrollmentStudentId(UUID orgId, UUID studentId);

    Optional<Submission> findByOrgIdAndAssignmentIdAndEnrollmentStudentId(UUID orgId, UUID assignmentId,
            UUID studentId);

    boolean existsByOrgIdAndAssignmentId(UUID orgId, UUID assignmentId);

    boolean existsByOrgIdAndAssignmentIdAndScoreNotNull(UUID orgId, UUID assignmentId);

    /** Only what the list of assignments counts. */
    @Query("""
            select s.assignment.id as assignmentId, s.enrollment.student.id as studentId, s.score as score
            from Submission s where s.orgId = :orgId and s.assignment.id in :assignmentIds""")
    List<Mark> findMarks(UUID orgId, Collection<UUID> assignmentIds);

    /** Work that nobody has graded yet, by assignment; the earliest deadline first. */
    @Query("""
            select a.id as assignmentId, a.title as title, c.id as classId, c.name as className, count(s) as waiting
            from Submission s join s.assignment a join a.studyClass c
            where s.orgId = :orgId and c.id in :classIds and s.score is null
            group by a.id, a.title, a.dueAt, c.id, c.name order by a.dueAt, a.title""")
    List<Waiting> findWaiting(UUID orgId, Collection<UUID> classIds);

    interface Mark {

        UUID getAssignmentId();

        UUID getStudentId();

        BigDecimal getScore();
    }

    interface Waiting {

        UUID getAssignmentId();

        String getTitle();

        UUID getClassId();

        String getClassName();

        long getWaiting();
    }
}
