package com.tutorhub.studyclass.repository;

import com.tutorhub.studyclass.entity.ClassStatus;
import com.tutorhub.studyclass.entity.StudyClass;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface StudyClassRepository extends JpaRepository<StudyClass, UUID> {

    List<StudyClass> findByOrgIdOrderByName(UUID orgId);

    Optional<StudyClass> findByIdAndOrgId(UUID id, UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudyClass> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    boolean existsByIdAndOrgIdAndStatus(UUID id, UUID orgId, ClassStatus status);

    long countByOrgIdAndStatusNot(UUID orgId, ClassStatus status);
}
