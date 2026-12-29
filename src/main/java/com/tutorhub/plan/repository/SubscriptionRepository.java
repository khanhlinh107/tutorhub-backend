package com.tutorhub.plan.repository;

import com.tutorhub.plan.entity.Subscription;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    Optional<Subscription> findByOrgIdAndActiveMarkerTrue(UUID orgId);

    List<Subscription> findByOrgIdInAndActiveMarkerTrue(Collection<UUID> orgIds);
}
