package com.tutorhub.admin.dto;

import com.tutorhub.organization.entity.AccessStatus;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.plan.entity.PlanCode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {
    }

    /** Operational data only; never student records or transactions. */
    public record OrganizationRow(UUID id, String name, OrganizationModel model, AccessStatus status,
            PlanCode plan, Instant planEndsAt, Instant createdAt) {
    }

    public record OrganizationPage(List<OrganizationRow> items, int page, int size, long total) {
    }

    public record ActivatePlanRequest(@NotNull PlanCode plan, @NotNull @Min(1) @Max(24) Integer months,
            @Size(max = 255) String note) {
    }
}
