package com.tutorhub.organization.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.organization.dto.OrganizationResponse;
import com.tutorhub.organization.dto.UpdateOrganizationRequest;
import com.tutorhub.organization.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organization")
@Tag(name = "Organization", description = "FR02 - settings of the current organization (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class OrganizationController {

    private final OrganizationService service;

    public OrganizationController(OrganizationService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Get the current organization and its plan")
    public OrganizationResponse get(@AuthenticationPrincipal CurrentUser user) {
        return service.get(user.orgId());
    }

    @PatchMapping
    @Operation(summary = "Update name, model or the bank account that receives tuition")
    public OrganizationResponse update(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody UpdateOrganizationRequest request) {
        return service.update(user, request);
    }
}
