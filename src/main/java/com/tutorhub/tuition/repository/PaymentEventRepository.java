package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.PaymentEvent;
import com.tutorhub.tuition.entity.PaymentEventStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, UUID> {

    boolean existsByOrgIdAndProviderAndProviderEventId(UUID orgId, String provider, String providerEventId);

    Optional<PaymentEvent> findByIdAndOrgId(UUID id, UUID orgId);

    Page<PaymentEvent> findByOrgIdAndStatus(UUID orgId, PaymentEventStatus status, Pageable page);

    long countByOrgIdAndStatus(UUID orgId, PaymentEventStatus status);

    @Query("select max(e.occurredAt) from PaymentEvent e where e.orgId = :orgId")
    Optional<Instant> findLastOccurredAt(UUID orgId);
}
