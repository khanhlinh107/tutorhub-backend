package com.tutorhub.auth.controller;

import com.tutorhub.auth.dto.AuthDtos.AcceptInvitationRequest;
import com.tutorhub.auth.dto.AuthDtos.EmailRequest;
import com.tutorhub.auth.dto.AuthDtos.InvitationPreview;
import com.tutorhub.auth.dto.AuthDtos.LoginRequest;
import com.tutorhub.auth.dto.AuthDtos.RegisterRequest;
import com.tutorhub.auth.dto.AuthDtos.ResetPasswordRequest;
import com.tutorhub.auth.dto.AuthDtos.SwitchOrganizationRequest;
import com.tutorhub.auth.dto.AuthDtos.TokenRequest;
import com.tutorhub.auth.dto.AuthDtos.TokenResponse;
import com.tutorhub.auth.service.AuthService;
import com.tutorhub.auth.service.SessionService;
import com.tutorhub.auth.service.SessionService.Session;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.common.security.RateLimiter;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.config.SecurityProperties;
import com.tutorhub.organization.service.InvitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth", description = "FR01 - accounts and sessions")
public class AuthController {

    public static final String REFRESH_COOKIE = "tutorhub_refresh";

    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    private static final int LOGIN_LIMIT = 10;
    private static final Duration PUBLIC_WINDOW = Duration.ofHours(1);
    private static final int PUBLIC_LIMIT = 20;

    private final AuthService auth;
    private final SessionService sessions;
    private final InvitationService invitations;
    private final RateLimiter limiter;
    private final SecurityProperties properties;

    public AuthController(AuthService auth, SessionService sessions, InvitationService invitations,
            RateLimiter limiter, SecurityProperties properties) {
        this.auth = auth;
        this.sessions = sessions;
        this.invitations = invitations;
        this.limiter = limiter;
        this.properties = properties;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register an OWNER and the first organization, then send a verification email")
    public void register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        limitPublic("register", http);
        auth.register(request);
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Send the verification email again; the answer never reveals if the address exists")
    public void resendVerification(@Valid @RequestBody EmailRequest request, HttpServletRequest http) {
        limitPublic("resend", http);
        auth.resendVerification(request.email());
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Verify the email with the one-time token")
    public void verifyEmail(@Valid @RequestBody TokenRequest request) {
        auth.verifyEmail(request.token());
    }

    @PostMapping("/login")
    @Operation(summary = "Log in; returns an access token and sets the refresh cookie")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String key = "login:" + http.getRemoteAddr() + ":" + request.email().strip().toLowerCase(Locale.ROOT);
        limiter.acquire(key, LOGIN_LIMIT, LOGIN_WINDOW);
        Session session = auth.login(request.email(), request.password());
        limiter.reset(key);
        return withCookie(session);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange the refresh cookie for a new access token")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withCookie(sessions.refresh(refreshToken));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke this session; works even after the access token expired")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        sessions.end(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @PostMapping("/switch-organization")
    @Operation(summary = "Work in another organization or role of the same account")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public ResponseEntity<TokenResponse> switchOrganization(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody SwitchOrganizationRequest request,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return withCookie(sessions.switchTo(user, request.membershipId(), refreshToken));
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Send a reset link; the answer never reveals if the address exists")
    public void forgotPassword(@Valid @RequestBody EmailRequest request, HttpServletRequest http) {
        limitPublic("forgot", http);
        auth.forgotPassword(request.email());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Set a new password with the one-time token and end all sessions")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request.token(), request.password());
    }

    @PostMapping("/invitations/preview")
    @Operation(summary = "Show who sent the invitation before accepting it")
    public InvitationPreview previewInvitation(@Valid @RequestBody TokenRequest request) {
        return invitations.preview(request.token());
    }

    @PostMapping("/invitations/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Accept an invitation, creating the account when needed")
    public void acceptInvitation(@Valid @RequestBody AcceptInvitationRequest request) {
        invitations.accept(request);
    }

    private void limitPublic(String action, HttpServletRequest http) {
        limiter.acquire(action + ":" + http.getRemoteAddr(), PUBLIC_LIMIT, PUBLIC_WINDOW);
    }

    private ResponseEntity<TokenResponse> withCookie(Session session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), properties.refreshTokenTtl()).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new TokenResponse(session.accessToken(), properties.accessTokenTtl().toSeconds(),
                        session.membershipId()));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(properties.cookieSecure())
                .sameSite("Strict").path("/api/auth").maxAge(maxAge).build();
    }
}
