package com.tutorhub.student.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.exception.NotFoundException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.InvitationRepository;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.InvitationAccepted;
import com.tutorhub.organization.service.InvitationService;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.student.dto.GuardianDtos.AccountResponse;
import com.tutorhub.student.dto.GuardianDtos.AccountStatus;
import com.tutorhub.student.entity.Guardian;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.entity.Student;
import com.tutorhub.student.repository.GuardianRepository;
import com.tutorhub.student.repository.StudentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Invites students and guardians, and connects the account to the profile when the invitation is accepted. */
@Service
@Transactional(readOnly = true)
public class StudentAccountService {

    private final StudentRepository students;
    private final GuardianRepository guardians;
    private final InvitationService invitationService;
    private final InvitationRepository invitations;
    private final MembershipRepository memberships;
    private final OrganizationService organizations;
    private final UserRepository users;
    private final AuditService audit;

    public StudentAccountService(StudentRepository students, GuardianRepository guardians,
            InvitationService invitationService, InvitationRepository invitations, MembershipRepository memberships,
            OrganizationService organizations, UserRepository users, AuditService audit) {
        this.students = students;
        this.guardians = guardians;
        this.invitationService = invitationService;
        this.invitations = invitations;
        this.memberships = memberships;
        this.organizations = organizations;
        this.users = users;
        this.audit = audit;
    }

    public AccountResponse accountOf(Student student) {
        if (student.getUserId() != null) {
            return new AccountResponse(AccountStatus.ACTIVE,
                    users.findById(student.getUserId()).map(User::getEmail).orElse(null));
        }
        Instant now = Instant.now();
        return invitations.findByOrganizationIdAndStudentIdAndAcceptedAtIsNullAndRevokedAtIsNull(
                        student.getOrgId(), student.getId()).stream()
                .filter(i -> i.isPending(now)).findFirst()
                .map(i -> new AccountResponse(AccountStatus.INVITED, i.getEmail()))
                .orElse(new AccountResponse(AccountStatus.NONE, null));
    }

    @Transactional
    public void inviteStudent(CurrentUser user, UUID id, String rawEmail) {
        Student student = students.findForUpdateByIdAndOrgId(id, user.orgId())
                .orElseThrow(() -> new NotFoundException("Student not found"));
        requireInvitable(student.getStatus(), student.getUserId());
        String email = rawEmail.strip().toLowerCase(Locale.ROOT);
        requireNoMembership(user.orgId(), email, Role.STUDENT);
        Invitation created = invitationService.inviteStudent(organizations.getEntity(user.orgId()), email, id);
        audit.record(user, user.orgId(), "STUDENT_INVITED", "invitation", created.getId(), null,
                Map.of("email", email, "studentId", id));
    }

    /** Uses the email in the guardian's profile. */
    @Transactional
    public void inviteGuardian(CurrentUser user, UUID id) {
        Guardian guardian = guardians.findForUpdateByIdAndOrgId(id, user.orgId())
                .orElseThrow(() -> new NotFoundException("Guardian not found"));
        requireInvitable(guardian.getStatus(), guardian.getUserId());
        String email = guardian.getEmail();
        if (email == null) {
            throw ApiException.conflict("GUARDIAN_EMAIL_REQUIRED", "Add an email address before inviting");
        }
        requireNoMembership(user.orgId(), email, Role.PARENT);
        Invitation created = invitationService.inviteGuardian(organizations.getEntity(user.orgId()), email, id);
        audit.record(user, user.orgId(), "GUARDIAN_INVITED", "invitation", created.getId(), null,
                Map.of("email", email, "guardianId", id));
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void linkAccount(InvitationAccepted event) {
        Invitation invitation = event.invitation();
        UUID orgId = invitation.getOrganization().getId();
        if (invitation.getStudentId() != null) {
            students.findForUpdateByIdAndOrgId(invitation.getStudentId(), orgId).orElseThrow()
                    .setUserId(event.user().getId());
        } else if (invitation.getGuardianId() != null) {
            guardians.findForUpdateByIdAndOrgId(invitation.getGuardianId(), orgId).orElseThrow()
                    .setUserId(event.user().getId());
        }
    }

    private static void requireInvitable(ProfileStatus status, UUID userId) {
        if (status != ProfileStatus.ACTIVE) {
            throw ApiException.conflict("PROFILE_ARCHIVED", "Restore the profile first");
        }
        if (userId != null) {
            throw ApiException.conflict("ACCOUNT_ALREADY_LINKED", "This profile already has an account");
        }
    }

    private void requireNoMembership(UUID orgId, String email, Role role) {
        if (memberships.existsByOrganizationIdAndUserEmailAndRole(orgId, email, role)) {
            throw ApiException.conflict("EMAIL_IN_USE", "This address already belongs to another profile here");
        }
    }
}
