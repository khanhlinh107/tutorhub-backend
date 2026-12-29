package com.tutorhub.studyclass.repository;

import com.tutorhub.studyclass.entity.ClassTeacher;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Every method returns current assignments only; ended ones stay in the table as history. */
public interface ClassTeacherRepository extends JpaRepository<ClassTeacher, UUID> {

    @EntityGraph(attributePaths = "membership.user")
    List<ClassTeacher> findByOrgIdAndStudyClassIdInAndActiveMarkerTrueOrderByCreatedAt(UUID orgId,
            Collection<UUID> classIds);

    Optional<ClassTeacher> findByOrgIdAndStudyClassIdAndMembershipIdAndActiveMarkerTrue(UUID orgId, UUID classId,
            UUID membershipId);

    /** Classes a teacher may open: currently assigned and no longer a draft. */
    @Query("""
            select t.studyClass.id from ClassTeacher t
            where t.orgId = :orgId and t.membership.id = :membershipId and t.activeMarker = true
              and t.studyClass.status <> com.tutorhub.studyclass.entity.ClassStatus.DRAFT""")
    Set<UUID> findVisibleClassIds(UUID orgId, UUID membershipId);
}
