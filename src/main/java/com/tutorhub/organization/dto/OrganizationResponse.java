package com.tutorhub.organization.dto;

import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.plan.dto.PlanSummary;
import java.util.UUID;

public record OrganizationResponse(UUID id, String name, String slug, OrganizationModel model,
        String bankBin, String bankAccountNo, String bankAccountName, PlanSummary plan) {

    public static OrganizationResponse of(Organization o, PlanSummary plan) {
        return new OrganizationResponse(o.getId(), o.getName(), o.getSlug(), o.getModel(),
                o.getBankBin(), o.getBankAccountNo(), o.getBankAccountName(), plan);
    }
}
