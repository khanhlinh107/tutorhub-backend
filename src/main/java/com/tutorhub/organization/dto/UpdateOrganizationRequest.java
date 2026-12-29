package com.tutorhub.organization.dto;

import com.tutorhub.organization.entity.OrganizationModel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Missing fields keep their current value. The three bank fields always change together. */
public record UpdateOrganizationRequest(
        @Size(max = 120) @Pattern(regexp = ".*\\S.*") String name,
        OrganizationModel model,
        @Valid BankAccount bankAccount) {

    public record BankAccount(
            @NotNull @Pattern(regexp = "\\d{6}") String bin,
            @NotNull @Pattern(regexp = "[A-Za-z0-9]{4,19}") String accountNo,
            @NotNull @Size(max = 120) @Pattern(regexp = ".*\\S.*") String accountName) {
    }
}
