package com.tutorhub.auth.service;

import com.tutorhub.auth.dto.AuthDtos.CurrentOrganization;
import com.tutorhub.auth.dto.AuthDtos.MeResponse;
import com.tutorhub.auth.dto.AuthDtos.MembershipItem;
import com.tutorhub.auth.dto.AuthDtos.RegisterRequest;
import com.tutorhub.auth.entity.AuthToken;
import com.tutorhub.auth.entity.AuthTokenPurpose;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.entity.UserStatus;
import com.tutorhub.auth.repository.AuthTokenRepository;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.auth.service.SessionService.Session;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.security.SecureTokens;
import com.tutorhub.email.EmailMessage;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.organization.service.AccessService;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.service.PlanService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Duration VERIFY_TTL = Duration.ofHours(24);
    private static final Duration RESET_TTL = Duration.ofMinutes(30);

    private final UserRepository users;
    private final AuthTokenRepository authTokens;
    private final MembershipRepository memberships;
    private final OrganizationService organizations;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AccessService access;
    private final PlanService plans;
    private final ApplicationEventPublisher events;
    private final String frontendUrl;

    public AuthService(UserRepository users, AuthTokenRepository authTokens, MembershipRepository memberships,
            OrganizationService organizations, PasswordService passwords, SessionService sessions,
            AccessService access, PlanService plans, ApplicationEventPublisher events,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.users = users;
        this.authTokens = authTokens;
        this.memberships = memberships;
        this.organizations = organizations;
        this.passwords = passwords;
        this.sessions = sessions;
        this.access = access;
        this.plans = plans;
        this.events = events;
        this.frontendUrl = frontendUrl;
    }

    @Transactional
    public void register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "This email is already registered");
        }
        User user = users.save(new User(email, passwords.encode(request.password()), request.fullName().strip()));
        Organization org = organizations.create(request.organizationName());
        memberships.save(new Membership(org, user, Role.OWNER));
        sendVerification(user);
    }

    /** Same result whether or not the address exists. */
    @Transactional
    public void resendVerification(String email) {
        users.findByEmail(normalize(email)).filter(u -> u.getStatus() == UserStatus.PENDING)
                .ifPresent(this::sendVerification);
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        consume(rawToken, AuthTokenPurpose.VERIFY_EMAIL).confirmEmail();
    }

    @Transactional
    public Session login(String email, String password) {
        User user = users.findByEmail(normalize(email)).orElse(null);
        if (!passwords.matches(password, user == null ? null : user.getPasswordHash())) {
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
        }
        if (user.getStatus() == UserStatus.PENDING) {
            throw ApiException.forbidden("EMAIL_NOT_VERIFIED", "Verify your email before logging in");
        }
        return sessions.start(access.resolveDefault(user));
    }

    /** Same result whether or not the address exists. */
    @Transactional
    public void forgotPassword(String email) {
        users.findByEmail(normalize(email)).filter(u -> u.getStatus() != UserStatus.LOCKED).ifPresent(user -> {
            String link = link(user, AuthTokenPurpose.RESET_PASSWORD, RESET_TTL, "/reset-password");
            events.publishEvent(new EmailMessage(user.getEmail(), "TutorHub - Đặt lại mật khẩu", """
                    Chào %s,

                    Mở liên kết sau để đặt mật khẩu mới. Liên kết có hiệu lực 30 phút và chỉ dùng được một lần:
                    %s

                    Nếu bạn không yêu cầu, hãy bỏ qua email này.""".formatted(user.getFullName(), link)));
        });
    }

    /** The token proves the user owns the mailbox, so this also verifies the email. */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        User user = consume(rawToken, AuthTokenPurpose.RESET_PASSWORD);
        user.setPasswordHash(passwords.encode(newPassword));
        user.confirmEmail();
        sessions.endAll(user.getId());
    }

    @Transactional(readOnly = true)
    public MeResponse me(CurrentUser current) {
        User user = users.findById(current.userId()).orElseThrow();
        List<Membership> all = memberships.findByUserIdOrderByCreatedAt(user.getId());
        CurrentOrganization organization = all.stream()
                .filter(m -> m.getId().equals(current.membershipId()))
                .map(Membership::getOrganization)
                .map(o -> new CurrentOrganization(o.getId(), o.getName(), o.getModel(), plans.summary(o.getId())))
                .findFirst().orElse(null);
        List<MembershipItem> items = all.stream()
                .filter(m -> m.getStatus() == AccessStatus.ACTIVE)
                .map(m -> new MembershipItem(m.getId(), m.getOrganization().getId(), m.getOrganization().getName(),
                        m.getRole()))
                .toList();
        return new MeResponse(user.getId(), user.getEmail(), user.getFullName(), current.role(),
                current.membershipId(), organization, items);
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private void sendVerification(User user) {
        String link = link(user, AuthTokenPurpose.VERIFY_EMAIL, VERIFY_TTL, "/verify-email");
        events.publishEvent(new EmailMessage(user.getEmail(), "TutorHub - Xác minh email", """
                Chào %s,

                Mở liên kết sau để xác minh email và kích hoạt tài khoản. Liên kết có hiệu lực 24 giờ:
                %s

                Nếu bạn không đăng ký TutorHub, hãy bỏ qua email này.""".formatted(user.getFullName(), link)));
    }

    /** Only the newest link works. The token sits after '#', so browsers never send it to a server or in Referer. */
    private String link(User user, AuthTokenPurpose purpose, Duration ttl, String path) {
        Instant now = Instant.now();
        authTokens.invalidateAll(user.getId(), purpose, now);
        String raw = SecureTokens.generate();
        authTokens.save(new AuthToken(user, purpose, SecureTokens.hash(raw), now.plus(ttl)));
        return frontendUrl + path + "#token=" + raw;
    }

    private User consume(String rawToken, AuthTokenPurpose purpose) {
        AuthToken token = authTokens.findByTokenHashAndPurpose(SecureTokens.hash(rawToken), purpose)
                .orElseThrow(AuthService::invalidToken);
        if (authTokens.consume(token.getId(), Instant.now()) != 1) {
            throw invalidToken();
        }
        return token.getUser();
    }

    private static ApiException invalidToken() {
        return ApiException.badRequest("INVALID_TOKEN", "The link is invalid, expired or already used");
    }
}
