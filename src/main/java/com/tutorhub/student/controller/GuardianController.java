package com.tutorhub.student.controller;

import com.tutorhub.common.api.PageResponse;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.student.dto.GuardianDtos.GuardianProfile;
import com.tutorhub.student.dto.GuardianDtos.GuardianResponse;
import com.tutorhub.student.dto.GuardianDtos.UpdateGuardianRequest;
import com.tutorhub.student.entity.ProfileStatus;
import com.tutorhub.student.service.GuardianService;
import com.tutorhub.student.service.StudentAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/guardians")
@Tag(name = "Guardians", description = "FR04 - OWNER only")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class GuardianController {

    private final GuardianService service;
    private final StudentAccountService accounts;

    public GuardianController(GuardianService service, StudentAccountService accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    @GetMapping
    @Operation(summary = "Search guardians by name, email or phone")
    public PageResponse<GuardianResponse> list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) String q, @RequestParam(required = false) ProfileStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, q, status, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a guardian without linking a student yet")
    public GuardianResponse create(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody GuardianProfile request) {
        return service.create(user, request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update the contact, archive or restore")
    public GuardianResponse update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateGuardianRequest request) {
        return service.update(user, id, request);
    }

    @PostMapping("/{id}/invitation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Invite the guardian by the email in the profile; replaces an earlier invitation")
    public void invite(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        accounts.inviteGuardian(user, id);
    }
}
