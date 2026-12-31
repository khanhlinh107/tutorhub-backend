package com.tutorhub.studyclass.repository;

import com.tutorhub.studyclass.entity.Enrollment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {

    @EntityGraph(attributePaths = "student")
    List<Enrollment> findByOrgIdAndStudyClassIdOrderByStartDateAscCreatedAtAsc(UUID orgId, UUID classId);

    /** Every period of every student in these classes, past and current. */
    @EntityGraph(attributePaths = "student")
    List<Enrollment> findByOrgIdAndStudyClassIdIn(UUID orgId, Collection<UUID> classIds);

    @EntityGraph(attributePaths = "studyClass")
    List<Enrollment> findByOrgIdAndStudentIdOrderByStartDateDescCreatedAtDesc(UUID orgId, UUID studentId);

    @EntityGraph(attributePaths = "studyClass")
    List<Enrollment> findByOrgIdAndStudentIdInAndActiveMarkerTrueOrderByStartDate(UUID orgId,
            Collection<UUID> studentIds);

    /** Every period of one student in one class, past and current. */
    List<Enrollment> findByOrgIdAndStudyClassIdAndStudentId(UUID orgId, UUID classId, UUID studentId);

    /** Every period of these students in one class, past and current. */
    @EntityGraph(attributePaths = "studyClass")
    List<Enrollment> findByOrgIdAndStudyClassIdAndStudentIdIn(UUID orgId, UUID classId, Collection<UUID> studentIds);

    @EntityGraph(attributePaths = {"student", "studyClass"})
    Optional<Enrollment> findByIdAndOrgIdAndStudyClassId(UUID id, UUID orgId, UUID classId);

    long countByOrgIdAndStudyClassIdAndActiveMarkerTrue(UUID orgId, UUID classId);

    boolean existsByOrgIdAndStudentIdAndActiveMarkerTrue(UUID orgId, UUID studentId);

    @Query("""
            select e.studyClass.id as classId, count(e) as students from Enrollment e
            where e.orgId = :orgId and e.activeMarker = true group by e.studyClass.id""")
    List<ClassSize> countActiveByClass(UUID orgId);

    interface ClassSize {

        UUID getClassId();

        long getStudents();
    }
}
