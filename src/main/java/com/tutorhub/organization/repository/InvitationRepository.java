package com.tutorhub.organization.repository;

import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.entity.Role;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    @EntityGraph(attributePaths = "organization")
    Optional<Invitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Invitation> findForUpdateByTokenHash(String tokenHash);

    Optional<Invitation> findByIdAndOrganizationIdAndRole(UUID id, UUID orgId, Role role);

    List<Invitation> findByOrganizationIdAndRoleAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(
            UUID orgId, Role role);

    List<Invitation> findByOrganizationIdAndEmailAndRoleAndAcceptedAtIsNullAndRevokedAtIsNull(
            UUID orgId, String email, Role role);

    List<Invitation> findByOrganizationIdAndStudentIdAndAcceptedAtIsNullAndRevokedAtIsNull(UUID orgId, UUID studentId);

    List<Invitation> findByOrganizationIdAndGuardianIdInAndAcceptedAtIsNullAndRevokedAtIsNull(
            UUID orgId, Collection<UUID> guardianIds);
}
