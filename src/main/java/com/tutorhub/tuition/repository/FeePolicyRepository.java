package com.tutorhub.tuition.repository;

import com.tutorhub.tuition.entity.FeePolicy;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeePolicyRepository extends JpaRepository<FeePolicy, UUID> {

    /** Newest first. */
    List<FeePolicy> findByOrgIdAndStudyClassIdOrderByEffectiveFromDesc(UUID orgId, UUID classId);

    /** Oldest first, so the last one per class is the one in force on {@code day}. */
    List<FeePolicy> findByOrgIdAndEffectiveFromLessThanEqualOrderByEffectiveFrom(UUID orgId, LocalDate day);
}
