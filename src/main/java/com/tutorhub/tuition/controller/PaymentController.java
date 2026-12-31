package com.tutorhub.tuition.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.tuition.dto.PaymentDtos.CancelPaymentRequest;
import com.tutorhub.tuition.dto.PaymentDtos.PaymentList;
import com.tutorhub.tuition.dto.PaymentDtos.Receipt;
import com.tutorhub.tuition.dto.PaymentDtos.RecordPaymentRequest;
import com.tutorhub.tuition.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.YearMonth;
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
@RequestMapping("/api")
@Tag(name = "Payments", description = "FR11 - money received and receipts (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/invoices/{invoiceId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record money received for an invoice, all of it or a part; returns the receipt")
    public Receipt record(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID invoiceId,
            @Valid @RequestBody RecordPaymentRequest request) {
        return service.record(user, invoiceId, request);
    }

    @GetMapping("/payments")
    @Operation(summary = "Money received in a month, by the day it was received, with its sum")
    public PaymentList list(@AuthenticationPrincipal CurrentUser user, @RequestParam YearMonth month,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, month, page, size);
    }

    @GetMapping("/payments/{id}/receipt")
    @Operation(summary = "Get the receipt of a payment")
    public Receipt receipt(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.receipt(user, id);
    }

    @PatchMapping("/payments/{id}")
    @Operation(summary = "Cancel a payment that was recorded by mistake, with a reason")
    public Receipt cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody CancelPaymentRequest request) {
        return service.cancel(user, id, request);
    }
}
