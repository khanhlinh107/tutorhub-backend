package com.tutorhub.organization.dto;

import com.tutorhub.organization.entity.Organization;
import com.tutorhub.organization.entity.OrganizationModel;
import com.tutorhub.plan.dto.PlanSummary;
import java.util.UUID;

public record OrganizationResponse(UUID id, String name, String slug, OrganizationModel model,
        String bankBin, String bankAccountNo, String bankAccountName, PlanSummary plan, Usage usage) {

    /** What counts towards the plan limits: classes that are not closed and students that are not archived. */
    public record Usage(long classes, long students) {
    }

    public static OrganizationResponse of(Organization o, PlanSummary plan, Usage usage) {
        return new OrganizationResponse(o.getId(), o.getName(), o.getSlug(), o.getModel(),
                o.getBankBin(), o.getBankAccountNo(), o.getBankAccountName(), plan, usage);
    }
}
