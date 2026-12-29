package com.tutorhub.organization.service;

import com.tutorhub.auth.dto.AuthDtos.AcceptInvitationRequest;
import com.tutorhub.auth.dto.AuthDtos.InvitationPreview;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.entity.UserStatus;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.auth.service.PasswordService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.SecureTokens;
import com.tutorhub.email.EmailMessage;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Invitation;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.InvitationRepository;
import com.tutorhub.organization.repository.MembershipRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvitationService {

    private static final Duration TTL = Duration.ofDays(7);
    private static final Map<Role, String> ROLE_NAMES =
            Map.of(Role.TEACHER, "giáo viên", Role.PARENT, "phụ huynh", Role.STUDENT, "học sinh");

    private final InvitationRepository invitations;
    private final MembershipRepository memberships;
    private final UserRepository users;
    private final PasswordService passwords;
    private final ApplicationEventPublisher events;
    private final String frontendUrl;

    public InvitationService(InvitationRepository invitations, MembershipRepository memberships, UserRepository users,
            PasswordService passwords, ApplicationEventPublisher events,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.invitations = invitations;
        this.memberships = memberships;
        this.users = users;
        this.passwords = passwords;
        this.events = events;
        this.frontendUrl = frontendUrl;
    }

    @Transactional
    public Invitation inviteTeacher(Organization org, String email) {
        return create(org, email, Role.TEACHER, null, null);
    }

    @Transactional
    public Invitation inviteStudent(Organization org, String email, UUID studentId) {
        revokeForStudent(org.getId(), studentId);
        return create(org, email, Role.STUDENT, studentId, null);
    }

    @Transactional
    public Invitation inviteGuardian(Organization org, String email, UUID guardianId) {
        revokeForGuardian(org.getId(), guardianId);
        return create(org, email, Role.PARENT, null, guardianId);
    }

    @Transactional
    public void revokeForStudent(UUID orgId, UUID studentId) {
        revoke(invitations.findByOrganizationIdAndStudentIdAndAcceptedAtIsNullAndRevokedAtIsNull(orgId, studentId));
    }

    @Transactional
    public void revokeForGuardian(UUID orgId, UUID guardianId) {
        revoke(invitations.findByOrganizationIdAndGuardianIdInAndAcceptedAtIsNullAndRevokedAtIsNull(
                orgId, List.of(guardianId)));
    }

    private static void revoke(List<Invitation> open) {
        Instant now = Instant.now();
        open.forEach(old -> old.setRevokedAt(now));
    }

    /** Replaces any open invitation to the same address, so only the newest link works. */
    private Invitation create(Organization org, String email, Role role, UUID studentId, UUID guardianId) {
        revoke(invitations.findByOrganizationIdAndEmailAndRoleAndAcceptedAtIsNullAndRevokedAtIsNull(
                org.getId(), email, role));
        String raw = SecureTokens.generate();
        Invitation created = invitations.save(new Invitation(org, email, role, studentId, guardianId,
                SecureTokens.hash(raw), Instant.now().plus(TTL)));
        events.publishEvent(new EmailMessage(email, "TutorHub - Lời mời tham gia đơn vị", """
                Bạn được mời tham gia "%s" trên TutorHub với vai trò %s.

                Mở liên kết sau để nhận lời mời. Liên kết có hiệu lực 7 ngày:
                %s/accept-invitation#token=%s

                Nếu bạn không biết đơn vị này, hãy bỏ qua email.""".formatted(org.getName(), ROLE_NAMES.get(role),
                frontendUrl, raw)));
        return created;
    }

    @Transactional(readOnly = true)
    public InvitationPreview preview(String rawToken) {
        Invitation invitation = usable(invitations.findByTokenHash(SecureTokens.hash(rawToken)));
        boolean accountExists = users.findByEmail(invitation.getEmail())
                .filter(u -> u.getStatus() != UserStatus.PENDING).isPresent();
        return new InvitationPreview(invitation.getOrganization().getName(), invitation.getEmail(),
                invitation.getRole(), accountExists);
    }

    /**
     * The emailed token proves mailbox ownership. An active account keeps its password; a missing or
     * never-verified one gets the name and password from this request, because whoever registered the
     * unverified account may not be the mailbox owner.
     */
    @Transactional
    public void accept(AcceptInvitationRequest request) {
        Invitation invitation = usable(invitations.findForUpdateByTokenHash(SecureTokens.hash(request.token())));
        User user = users.findByEmail(invitation.getEmail()).orElse(null);
        if (user == null || user.getStatus() == UserStatus.PENDING) {
            if (request.fullName() == null || request.fullName().isBlank() || request.password() == null
                    || request.password().isBlank()) {
                throw ApiException.badRequest("ACCOUNT_DETAILS_REQUIRED", "Full name and password are required");
            }
            String hash = passwords.encode(request.password());
            if (user == null) {
                user = new User(invitation.getEmail(), hash, request.fullName().strip());
            } else {
                user.setPasswordHash(hash);
                user.setFullName(request.fullName().strip());
            }
            user.confirmEmail();
            user = users.save(user);
        } else if (user.getStatus() == UserStatus.LOCKED || user.getPlatformRole() != null) {
            throw ApiException.forbidden("ACCESS_LOCKED", "This account cannot accept the invitation");
        }
        invitation.setAcceptedAt(Instant.now());
        memberships.save(new Membership(invitation.getOrganization(), user, invitation.getRole()));
        events.publishEvent(new InvitationAccepted(invitation, user));
    }

    private static Invitation usable(Optional<Invitation> found) {
        return found.filter(i -> i.isPending(Instant.now()))
                .filter(i -> i.getOrganization().getStatus() == AccessStatus.ACTIVE)
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN",
                        "The link is invalid, expired or already used"));
    }
}
