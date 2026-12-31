package com.tutorhub.tuition.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.tuition.dto.FeeDtos.ClassFees;
import com.tutorhub.tuition.dto.FeeDtos.CurrentFee;
import com.tutorhub.tuition.dto.FeeDtos.SetFeeRequest;
import com.tutorhub.tuition.service.FeePolicyService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Fee policies", description = "FR09 - prices of classes (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class FeePolicyController {

    private final FeePolicyService service;

    public FeePolicyController(FeePolicyService service) {
        this.service = service;
    }

    @GetMapping("/fee-policies")
    @Operation(summary = "This month's price of every class that has one")
    public List<CurrentFee> current(@AuthenticationPrincipal CurrentUser user) {
        return service.current(user.orgId());
    }

    @GetMapping("/classes/{classId}/fee-policy")
    @Operation(summary = "The price of a class with earlier and later prices")
    public ClassFees get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId) {
        return service.get(user, classId);
    }

    @PatchMapping("/classes/{classId}/fee-policy")
    @Operation(summary = "Set the price from a month on; 409 when that month already has issued invoices")
    public ClassFees set(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @Valid @RequestBody SetFeeRequest request) {
        return service.set(user, classId, request);
    }
}
