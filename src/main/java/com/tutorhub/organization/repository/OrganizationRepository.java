package com.tutorhub.organization.repository;

import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Organization;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    Optional<Organization> findBySlugAndStatus(String slug, AccessStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Organization> findForUpdateById(UUID id);
}
