package com.tutorhub.student.repository;

import com.tutorhub.student.entity.StudentGuardian;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every method returns current links only; ended links stay in the table as history. */
public interface StudentGuardianRepository extends JpaRepository<StudentGuardian, UUID> {

    @EntityGraph(attributePaths = "guardian")
    List<StudentGuardian> findByOrgIdAndStudentIdAndActiveMarkerTrueOrderByCreatedAt(UUID orgId, UUID studentId);

    @EntityGraph(attributePaths = "guardian")
    List<StudentGuardian> findByOrgIdAndStudentIdInAndActiveMarkerTrue(UUID orgId, Collection<UUID> studentIds);

    @EntityGraph(attributePaths = "student")
    List<StudentGuardian> findByOrgIdAndGuardianIdInAndActiveMarkerTrueOrderByCreatedAt(UUID orgId,
            Collection<UUID> guardianIds);

    @EntityGraph(attributePaths = {"student", "guardian"})
    Optional<StudentGuardian> findByOrgIdAndStudentIdAndGuardianIdAndActiveMarkerTrue(UUID orgId, UUID studentId,
            UUID guardianId);

    boolean existsByOrgIdAndGuardianIdAndActiveMarkerTrue(UUID orgId, UUID guardianId);
}
