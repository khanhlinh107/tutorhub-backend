package com.tutorhub.organization.repository;

import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Role;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    @EntityGraph(attributePaths = {"user", "organization"})
    Optional<Membership> findByIdAndUserId(UUID id, UUID userId);

    @EntityGraph(attributePaths = {"user", "organization"})
    List<Membership> findByUserIdOrderByCreatedAt(UUID userId);

    @EntityGraph(attributePaths = "user")
    List<Membership> findByOrganizationIdAndRoleOrderByCreatedAt(UUID orgId, Role role);

    @EntityGraph(attributePaths = "user")
    Optional<Membership> findByIdAndOrganizationIdAndRole(UUID id, UUID orgId, Role role);

    @EntityGraph(attributePaths = "user")
    Optional<Membership> findByIdAndOrganizationIdAndRoleIn(UUID id, UUID orgId, Collection<Role> roles);

    /** Locks the person's timetable while their lessons are checked for overlaps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Membership> findForUpdateByIdAndOrganizationIdAndRoleIn(UUID id, UUID orgId, Collection<Role> roles);

    boolean existsByOrganizationIdAndUserEmailAndRole(UUID orgId, String email, Role role);
}
