package com.tutorhub.audit.repository;

import com.tutorhub.audit.entity.AuditEvent;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    List<AuditEvent> findByOrgIdAndActionAndEntityIdInOrderByCreatedAtDesc(UUID orgId, String action,
            Collection<UUID> entityIds);
}
