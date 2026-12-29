package com.tutorhub.common.security;

import com.tutorhub.organization.entity.Role;
import java.util.UUID;

/**
 * Identity of the caller, loaded from the database on every request.
 * {@code orgId} and {@code membershipId} are null for SUPER_ADMIN.
 */
public record CurrentUser(UUID userId, UUID orgId, UUID membershipId, Role role) {
}
