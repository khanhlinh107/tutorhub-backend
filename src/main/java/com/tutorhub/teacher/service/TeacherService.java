package com.tutorhub.teacher.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.InvitationRepository;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.InvitationService;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.teacher.dto.TeacherDtos.InvitationResponse;
import com.tutorhub.teacher.dto.TeacherDtos.TeacherResponse;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Teachers of one center. Every lookup is scoped by the caller's organization. */
@Service
@Transactional(readOnly = true)
public class TeacherService {

    private final MembershipRepository memberships;
    private final InvitationRepository invitations;
    private final InvitationService invitationService;
    private final OrganizationService organizations;
    private final PlanService plans;
    private final AuditService audit;

    public TeacherService(MembershipRepository memberships, InvitationRepository invitations,
            InvitationService invitationService, OrganizationService organizations, PlanService plans,
            AuditService audit) {
        this.memberships = memberships;
        this.invitations = invitations;
        this.invitationService = invitationService;
        this.organizations = organizations;
        this.plans = plans;
        this.audit = audit;
    }

    public List<TeacherResponse> list(CurrentUser user) {
        requireCenter(user);
        return memberships.findByOrganizationIdAndRoleOrderByCreatedAt(user.orgId(), Role.TEACHER).stream()
                .map(TeacherResponse::of).toList();
    }

    public List<InvitationResponse> listInvitations(CurrentUser user) {
        requireCenter(user);
        Instant now = Instant.now();
        return invitations.findByOrganizationIdAndRoleAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(
                user.orgId(), Role.TEACHER).stream().map(i -> InvitationResponse.of(i, now)).toList();
    }

    @Transactional
    public InvitationResponse invite(CurrentUser user, String rawEmail) {
        Organization org = requireCenter(user);
        String email = rawEmail.strip().toLowerCase(Locale.ROOT);
        if (memberships.existsByOrganizationIdAndUserEmailAndRole(user.orgId(), email, Role.TEACHER)) {
            throw ApiException.conflict("ALREADY_MEMBER", "This person is already a teacher here");
        }
        Invitation created = invitationService.create(org, email, Role.TEACHER);
        audit.record(user, user.orgId(), "TEACHER_INVITED", "invitation", created.getId(), null, Map.of("email", email));
        return InvitationResponse.of(created, Instant.now());
    }

    @Transactional
    public void cancelInvitation(CurrentUser user, UUID id) {
        requireCenter(user);
        Invitation invitation = invitations.findByIdAndOrganizationIdAndRole(id, user.orgId(), Role.TEACHER)
                .filter(i -> i.getAcceptedAt() == null && i.getRevokedAt() == null)
                .orElseThrow(() -> new NotFoundException("Invitation not found"));
        invitation.setRevokedAt(Instant.now());
        audit.record(user, user.orgId(), "INVITATION_CANCELLED", "invitation", id,
                Map.of("email", invitation.getEmail()), null);
    }

    @Transactional
    public TeacherResponse updateStatus(CurrentUser user, UUID id, AccessStatus status) {
        requireCenter(user);
        Membership teacher = memberships.findByIdAndOrganizationIdAndRole(id, user.orgId(), Role.TEACHER)
                .orElseThrow(() -> new NotFoundException("Teacher not found"));
        AccessStatus before = teacher.getStatus();
        if (before != status) {
            teacher.setStatus(status);
            audit.record(user, user.orgId(), "TEACHER_STATUS_CHANGED", "membership", id,
                    Map.of("status", before), Map.of("status", status));
        }
        return TeacherResponse.of(teacher);
    }

    private Organization requireCenter(CurrentUser user) {
        Organization org = organizations.getEntity(user.orgId());
        plans.requireCenterFeature(org, Feature.MULTI_TEACHER);
        return org;
    }
}
