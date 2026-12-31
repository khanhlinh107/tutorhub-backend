package com.tutorhub.integration.repository;

import com.tutorhub.integration.entity.Integration;
import com.tutorhub.integration.entity.IntegrationType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationRepository extends JpaRepository<Integration, UUID> {

    Optional<Integration> findByOrgIdAndType(UUID orgId, IntegrationType type);
}
