package com.tutorhub.registration.controller;

import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.registration.dto.RegistrationDtos.DecideRequest;
import com.tutorhub.registration.dto.RegistrationDtos.RegistrationResponse;
import com.tutorhub.registration.entity.RegistrationStatus;
import com.tutorhub.registration.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/registrations")
@Tag(name = "Registrations", description = "FR06 - OWNER decides about registration requests")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class RegistrationController {

    private final RegistrationService service;

    public RegistrationController(RegistrationService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List requests with a confirmed email, with existing students of the same name")
    public PageResponse<RegistrationResponse> list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(defaultValue = "PENDING") RegistrationStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, status, page, size);
    }

    @PatchMapping("/{id}/decision")
    @Operation(summary = "Approve and enroll, put on the waiting list, or reject; the family is told by email")
    public RegistrationResponse decide(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody DecideRequest request) {
        return service.decide(user, id, request);
    }
}
