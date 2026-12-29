package com.tutorhub.organization.service;

import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.entity.UserStatus;
import com.tutorhub.auth.repository.UserRepository;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.Membership;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.repository.MembershipRepository;
import com.tutorhub.plan.entity.Feature;
import com.tutorhub.plan.service.PlanService;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads and checks the caller's current access. Runs on every request, so locking takes effect at once.
 * A denial must not mark the caller's transaction for rollback: callers may try another membership.
 */
@Service
@Transactional(readOnly = true, noRollbackFor = ApiException.class)
public class AccessService {

    private final UserRepository users;
    private final MembershipRepository memberships;
    private final PlanService plans;

    public AccessService(UserRepository users, MembershipRepository memberships, PlanService plans) {
        this.users = users;
        this.memberships = memberships;
        this.plans = plans;
    }

    /** @param membershipId null only for SUPER_ADMIN */
    public CurrentUser resolve(UUID userId, UUID membershipId) {
        if (membershipId == null) {
            User user = users.findById(userId).orElseThrow(AccessService::locked);
            if (user.getStatus() != UserStatus.ACTIVE || user.getPlatformRole() != Role.SUPER_ADMIN) {
                throw locked();
            }
            return new CurrentUser(userId, null, null, Role.SUPER_ADMIN);
        }
        return check(memberships.findByIdAndUserId(membershipId, userId).orElseThrow(AccessService::locked));
    }

    /** First membership the user can work in, oldest first. */
    public CurrentUser resolveDefault(User user) {
        if (user.getPlatformRole() == Role.SUPER_ADMIN) {
            return resolve(user.getId(), null);
        }
        ApiException denial = locked();
        for (Membership membership : memberships.findByUserIdOrderByCreatedAt(user.getId())) {
            try {
                return check(membership);
            } catch (ApiException ex) {
                denial = ex;
            }
        }
        throw denial;
    }

    private CurrentUser check(Membership m) {
        if (m.getUser().getStatus() != UserStatus.ACTIVE || m.getStatus() != AccessStatus.ACTIVE
                || m.getOrganization().getStatus() != AccessStatus.ACTIVE) {
            throw locked();
        }
        if (m.getRole() == Role.TEACHER) {
            plans.requireCenterFeature(m.getOrganization(), Feature.MULTI_TEACHER);
        }
        return new CurrentUser(m.getUser().getId(), m.getOrganization().getId(), m.getId(), m.getRole());
    }

    private static ApiException locked() {
        return ApiException.forbidden("ACCESS_LOCKED", "This account or organization is locked");
    }
}
