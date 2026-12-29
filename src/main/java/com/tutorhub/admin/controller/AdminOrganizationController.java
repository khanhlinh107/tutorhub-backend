package com.tutorhub.admin.controller;

import com.tutorhub.admin.dto.AdminDtos.ActivatePlanRequest;
import com.tutorhub.admin.dto.AdminDtos.OrganizationPage;
import com.tutorhub.admin.service.AdminOrganizationService;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.plan.dto.PlanSummary;
import com.tutorhub.plan.service.PlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/organizations")
@Tag(name = "Platform admin", description = "FR24, FR26 - SUPER_ADMIN only")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminOrganizationController {

    private final AdminOrganizationService service;
    private final PlanService plans;

    public AdminOrganizationController(AdminOrganizationService service, PlanService plans) {
        this.service = service;
        this.plans = plans;
    }

    @GetMapping
    @Operation(summary = "List organizations, newest first")
    public OrganizationPage list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @PostMapping("/{id}/subscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Activate or extend a paid plan after receiving the transfer")
    public PlanSummary activate(@AuthenticationPrincipal CurrentUser admin, @PathVariable UUID id,
            @Valid @RequestBody ActivatePlanRequest request) {
        return plans.activate(admin, id, request.plan(), request.months(), request.note());
    }
}
