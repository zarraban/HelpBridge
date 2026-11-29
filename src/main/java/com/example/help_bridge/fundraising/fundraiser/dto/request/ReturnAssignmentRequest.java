package com.example.help_bridge.fundraising.fundraiser.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ReturnAssignmentRequest(
        @NotBlank(message = "Return reason cannot be blank")
        @Size(min = 5, max = 500, message = "Return reason must be between 5 and 500 characters")
        String returnReason,
        @DecimalMin(value = "0.01", message = "Shortfall amount must be positive")
        @Digits(integer = 17, fraction = 2, message = "Shortfall amount has an invalid format")
        BigDecimal shortfallAmount
) {
    public ReturnAssignmentRequest(String returnReason) {
        this(returnReason, null);
    }
}
