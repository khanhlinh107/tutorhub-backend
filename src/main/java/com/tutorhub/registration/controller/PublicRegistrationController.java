package com.tutorhub.registration.controller;

import com.tutorhub.auth.dto.AuthDtos.TokenRequest;
import com.tutorhub.common.security.RateLimiter;
import com.tutorhub.registration.dto.RegistrationDtos.AdmissionsPage;
import com.tutorhub.registration.dto.RegistrationDtos.SubmitRegistration;
import com.tutorhub.registration.dto.RegistrationDtos.VerifiedRegistration;
import com.tutorhub.registration.service.PublicRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/{orgSlug}")
@Tag(name = "Public admissions", description = "FR06 - no account needed")
public class PublicRegistrationController {

    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int LIMIT_PER_ADDRESS = 20;
    /** Keeps the form from flooding someone else's mailbox. */
    private static final int LIMIT_PER_EMAIL = 5;

    private final PublicRegistrationService service;
    private final RateLimiter limiter;

    public PublicRegistrationController(PublicRegistrationService service, RateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    @GetMapping("/classes")
    @Operation(summary = "List the classes that take registrations")
    public AdmissionsPage classes(@PathVariable String orgSlug) {
        return service.openClasses(orgSlug);
    }

    @PostMapping("/registrations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Ask for a place; the answer is the same whether or not the family is known")
    public void submit(@PathVariable String orgSlug, @Valid @RequestBody SubmitRegistration request,
            HttpServletRequest http) {
        limiter.acquire("registration:" + http.getRemoteAddr(), LIMIT_PER_ADDRESS, WINDOW);
        limiter.acquire("registration-email:" + request.email().strip().toLowerCase(Locale.ROOT), LIMIT_PER_EMAIL,
                WINDOW);
        service.submit(orgSlug, request);
    }

    @PostMapping("/registrations/verify")
    @Operation(summary = "Confirm the email address with the emailed token; only then the owner sees the request")
    public VerifiedRegistration verify(@PathVariable String orgSlug, @Valid @RequestBody TokenRequest request) {
        return service.verify(orgSlug, request.token());
    }
}
