package com.tutorhub.tuition.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.tuition.dto.ReconciliationDtos.BankTransaction;
import com.tutorhub.tuition.dto.ReconciliationDtos.BankTransactionList;
import com.tutorhub.tuition.dto.ReconciliationDtos.InvoiceChoice;
import com.tutorhub.tuition.dto.ReconciliationDtos.ResolveRequest;
import com.tutorhub.tuition.dto.ReconciliationDtos.SyncResult;
import com.tutorhub.tuition.entity.PaymentEventStatus;
import com.tutorhub.tuition.service.GatewayService;
import com.tutorhub.tuition.service.ReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/reconciliation")
@Tag(name = "Reconciliation", description = "FR12 - bank transfers and the invoices they pay (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReconciliationController {

    private final ReconciliationService service;
    private final GatewayService gateways;

    public ReconciliationController(ReconciliationService service, GatewayService gateways) {
        this.service = service;
        this.gateways = gateways;
    }

    @GetMapping
    @Operation(summary = "Bank transfers with one status; PENDING ones wait for a decision")
    public BankTransactionList list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(defaultValue = "PENDING") PaymentEventStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, status, page, size);
    }

    @GetMapping("/{id}/invoices")
    @Operation(summary = "Unpaid invoices a transfer may belong to; without q those that owe exactly its amount")
    public List<InvoiceChoice> choices(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @RequestParam(required = false) String q) {
        return service.choices(user, id, q);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Record a transfer for an invoice, reject it with a reason, or take a rejection back")
    public BankTransaction resolve(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody ResolveRequest request) {
        return service.resolve(user, id, request);
    }

    @PostMapping("/sync")
    @Operation(summary = "Ask the gateway for transfers of the last 30 days whose notification got lost")
    public SyncResult sync(@AuthenticationPrincipal CurrentUser user) {
        return gateways.sync(user);
    }
}
