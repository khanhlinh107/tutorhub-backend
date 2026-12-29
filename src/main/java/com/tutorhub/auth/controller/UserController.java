package com.tutorhub.auth.controller;

import com.tutorhub.auth.dto.AuthDtos.MeResponse;
import com.tutorhub.auth.service.AuthService;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Auth")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class UserController {

    private final AuthService auth;

    public UserController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/me")
    @Operation(summary = "Profile, current role and organization, and all organizations of the caller")
    public MeResponse me(@AuthenticationPrincipal CurrentUser user) {
        return auth.me(user);
    }
}
