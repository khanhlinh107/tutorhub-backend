package com.tutorhub.auth.service;

import com.tutorhub.auth.entity.RefreshToken;
import com.tutorhub.auth.repository.RefreshTokenRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.security.SecureTokens;
import com.tutorhub.config.SecurityProperties;
import com.tutorhub.organization.service.AccessService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh-token sessions. Each refresh replaces the token; using a replaced token later means it was
 * copied, so the whole family (one login) is revoked.
 */
@Service
public class SessionService {

    /** Two tabs may refresh with the same cookie at the same moment. */
    private static final Duration ROTATION_GRACE = Duration.ofSeconds(10);

    private final RefreshTokenRepository refreshTokens;
    private final AccessService access;
    private final JwtService jwt;
    private final SecurityProperties properties;

    public SessionService(RefreshTokenRepository refreshTokens, AccessService access, JwtService jwt,
            SecurityProperties properties) {
        this.refreshTokens = refreshTokens;
        this.access = access;
        this.jwt = jwt;
        this.properties = properties;
    }

    @Transactional
    public Session start(CurrentUser user) {
        return issue(user, UUID.randomUUID());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String rawToken) {
        RefreshToken current = find(rawToken);
        Instant now = Instant.now();
        if (current.getRevokedAt() != null || !current.getExpiresAt().isAfter(now)) {
            throw invalid();
        }
        if (current.getRotatedAt() != null && current.getRotatedAt().plus(ROTATION_GRACE).isBefore(now)) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw invalid();
        }
        CurrentUser user = access.resolve(current.getUserId(), current.getMembershipId());
        if (current.getRotatedAt() == null) {
            current.setRotatedAt(now);
        }
        return issue(user, current.getFamilyId());
    }

    /** Moves the session to another membership of the same user. */
    @Transactional
    public Session switchTo(CurrentUser caller, UUID membershipId, String rawToken) {
        CurrentUser target = access.resolve(caller.userId(), membershipId);
        RefreshToken current = find(rawToken);
        if (!current.getUserId().equals(caller.userId()) || current.getRevokedAt() != null
                || !current.getExpiresAt().isAfter(Instant.now())) {
            throw invalid();
        }
        refreshTokens.revokeFamily(current.getFamilyId(), Instant.now());
        return issue(target, UUID.randomUUID());
    }

    @Transactional
    public void end(String rawToken) {
        if (rawToken != null) {
            refreshTokens.findByTokenHash(SecureTokens.hash(rawToken))
                    .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId(), Instant.now()));
        }
    }

    @Transactional
    public void endAll(UUID userId) {
        refreshTokens.revokeAllOfUser(userId, Instant.now());
    }

    private RefreshToken find(String rawToken) {
        if (rawToken == null) {
            throw invalid();
        }
        return refreshTokens.findByTokenHash(SecureTokens.hash(rawToken)).orElseThrow(SessionService::invalid);
    }

    private Session issue(CurrentUser user, UUID familyId) {
        String raw = SecureTokens.generate();
        refreshTokens.save(new RefreshToken(user.userId(), user.membershipId(), familyId, SecureTokens.hash(raw),
                Instant.now().plus(properties.refreshTokenTtl())));
        return new Session(jwt.issue(user), raw, user.membershipId());
    }

    private static ApiException invalid() {
        return ApiException.unauthorized("SESSION_EXPIRED", "Session is invalid or expired");
    }

    public record Session(String accessToken, String refreshToken, UUID membershipId) {
    }
}
