package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.SandboxTransfer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SandboxTransferRepository extends JpaRepository<SandboxTransfer, UUID> {

    List<SandboxTransfer> findByOrgIdAndCreatedAtGreaterThanEqualOrderByCreatedAt(UUID orgId, Instant from);
}
