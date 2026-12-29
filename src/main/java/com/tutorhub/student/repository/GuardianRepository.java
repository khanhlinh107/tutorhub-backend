package com.tutorhub.student.repository;

import com.tutorhub.student.entity.Guardian;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

public interface GuardianRepository extends JpaRepository<Guardian, UUID>, JpaSpecificationExecutor<Guardian> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Guardian> findForUpdateByIdAndOrgId(UUID id, UUID orgId);

    List<Guardian> findByOrgId(UUID orgId);

    Optional<Guardian> findByOrgIdAndEmail(UUID orgId, String email);
}
