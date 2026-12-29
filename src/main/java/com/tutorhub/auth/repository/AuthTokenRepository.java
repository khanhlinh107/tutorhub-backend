package com.tutorhub.auth.repository;

import com.tutorhub.auth.entity.AuthToken;
import com.tutorhub.auth.entity.AuthTokenPurpose;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AuthTokenRepository extends JpaRepository<AuthToken, UUID> {

    Optional<AuthToken> findByTokenHashAndPurpose(String tokenHash, AuthTokenPurpose purpose);

    /** Returns 1 for exactly one caller, even when two requests use the same token at once. */
    @Modifying(flushAutomatically = true)
    @Query("update AuthToken t set t.usedAt = :now where t.id = :id and t.usedAt is null and t.expiresAt > :now")
    int consume(UUID id, Instant now);

    @Modifying(flushAutomatically = true)
    @Query("update AuthToken t set t.usedAt = :now where t.user.id = :userId and t.purpose = :purpose and t.usedAt is null")
    void invalidateAll(UUID userId, AuthTokenPurpose purpose, Instant now);
}
