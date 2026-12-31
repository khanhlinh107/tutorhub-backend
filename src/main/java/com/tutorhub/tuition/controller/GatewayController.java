package com.tutorhub.tuition.controller;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.tuition.dto.ReconciliationDtos.GatewayStatus;
import com.tutorhub.tuition.dto.ReconciliationDtos.TestTransferRequest;
import com.tutorhub.tuition.dto.ReconciliationDtos.TestTransferResult;
import com.tutorhub.tuition.dto.ReconciliationDtos.UpdateGatewayRequest;
import com.tutorhub.tuition.dto.ReconciliationDtos.WebhookResult;
import com.tutorhub.tuition.service.BankTransfer;
import com.tutorhub.tuition.service.GatewayService;
import com.tutorhub.tuition.service.SandboxGateway;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Payment gateway", description = "FR12 - the connection that reports bank transfers")
public class GatewayController {

    /** A notification is about one transfer, so a longer body is not one. */
    private static final int MAX_BODY_BYTES = 16_384;

    private final GatewayService service;

    public GatewayController(GatewayService service) {
        this.service = service;
    }

    @GetMapping("/payment-integration")
    @Operation(summary = "The payment gateway of the organization (OWNER)")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public GatewayStatus status(@AuthenticationPrincipal CurrentUser user) {
        return service.status(user);
    }

    @PatchMapping("/payment-integration")
    @Operation(summary = "Connect the test gateway or disconnect it (OWNER)")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public GatewayStatus update(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody UpdateGatewayRequest request) {
        return service.setConnected(user, request.connected());
    }

    @PostMapping("/payment-integration/test-transfers")
    @Operation(summary = "Make up a transfer at the test gateway, which then sends its notification (OWNER)")
    @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
    public TestTransferResult transfer(@AuthenticationPrincipal CurrentUser user,
            @Valid @RequestBody TestTransferRequest request) {
        return service.transfer(user, request);
    }

    /** Reads the raw body, because the signature covers its exact bytes. */
    @PostMapping("/webhooks/payments/{orgId}")
    @Operation(summary = "Notification of a payment gateway; no login, but a signature",
            parameters = @Parameter(in = ParameterIn.HEADER, name = SandboxGateway.SIGNATURE_HEADER,
                    description = "HMAC-SHA256 of the body in hexadecimal"),
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = BankTransfer.class))))
    public WebhookResult receive(@PathVariable UUID orgId, @Parameter(hidden = true) @RequestHeader HttpHeaders headers,
            HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "BODY_TOO_LARGE", "The notification is too large");
        }
        return new WebhookResult(service.receive(orgId, headers, body));
    }
}
