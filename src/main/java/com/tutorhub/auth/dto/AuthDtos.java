package com.tutorhub.auth.dto;

import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.plan.dto.PlanSummary;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(@NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 120) String organizationName) {
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {
    }

    public record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(max = 200) String token,
            @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record SwitchOrganizationRequest(@NotNull UUID membershipId) {
    }

    /** Name and password are required only when the invited address has no account yet. */
    public record AcceptInvitationRequest(@NotBlank @Size(max = 200) String token,
            @Size(max = 120) String fullName, @Size(min = 8, max = 72) String password) {
    }

    public record InvitationPreview(String organizationName, String email, Role role, boolean accountExists) {
    }

    /** The refresh token travels only in an HttpOnly cookie, never in the body. */
    public record TokenResponse(String accessToken, long expiresIn, UUID membershipId) {
    }

    public record MeResponse(UUID id, String email, String fullName, Role role, UUID membershipId,
            CurrentOrganization organization, List<MembershipItem> memberships) {
    }

    /** Null for SUPER_ADMIN. */
    public record CurrentOrganization(UUID id, String name, OrganizationModel model, PlanSummary plan) {
    }

    public record MembershipItem(UUID id, UUID organizationId, String organizationName, Role role) {
    }
}
