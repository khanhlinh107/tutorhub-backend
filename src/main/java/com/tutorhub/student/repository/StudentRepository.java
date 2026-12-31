package com.tutorhub.student.repository;

import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Student;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

public interface StudentRepository extends JpaRepository<Student, UUID>, JpaSpecificationExecutor<Student> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Student> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    List<Student> findByOrgId(UUID orgId);

    Optional<Student> findByOrgIdAndCode(UUID orgId, String code);

    boolean existsByIdAndOrgId(UUID id, UUID orgId);

    boolean existsByIdAndOrgIdAndStatus(UUID id, UUID orgId, ProfileStatus status);

    long countByOrgId(UUID orgId);

    long countByOrgIdAndStatus(UUID orgId, ProfileStatus status);
}
