package com.tutorhub.teacher.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.teacher.dto.TeacherDtos.InvitationResponse;
import com.tutorhub.teacher.dto.TeacherDtos.InviteTeacherRequest;
import com.tutorhub.teacher.dto.TeacherDtos.TeacherResponse;
import com.tutorhub.teacher.dto.TeacherDtos.UpdateTeacherStatusRequest;
import com.tutorhub.teacher.service.TeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teachers")
@Tag(name = "Teachers", description = "FR03 - centers on the Business plan (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class TeacherController {

    private final TeacherService service;

    public TeacherController(TeacherService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List teachers")
    public List<TeacherResponse> list(@AuthenticationPrincipal CurrentUser user) {
        return service.list(user);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Lock or unlock a teacher")
    public TeacherResponse updateStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateTeacherStatusRequest request) {
        return service.updateStatus(user, id, request.status());
    }

    @GetMapping("/invitations")
    @Operation(summary = "List invitations that are not accepted yet")
    public List<InvitationResponse> listInvitations(@AuthenticationPrincipal CurrentUser user) {
        return service.listInvitations(user);
    }

    @PostMapping("/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Invite a teacher by email; replaces an earlier invitation to the same address")
    public InvitationResponse invite(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody InviteTeacherRequest request) {
        return service.invite(user, request.email());
    }

    @DeleteMapping("/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel an invitation")
    public void cancelInvitation(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        service.cancelInvitation(user, id);
    }
}
