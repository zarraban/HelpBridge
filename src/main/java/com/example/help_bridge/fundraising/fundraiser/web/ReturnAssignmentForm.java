package com.example.help_bridge.fundraising.fundraiser.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ReturnAssignmentForm(
        @NotBlank(message = "Вкажіть причину повернення")
        @Size(min = 5, max = 500, message = "Причина має містити від 5 до 500 символів") String returnReason,
        @DecimalMin(value = "0.01", message = "Сума, якої не вистачає, має бути більшою за нуль")
        @Digits(integer = 17, fraction = 2, message = "Вкажіть суму з не більше ніж двома знаками після коми")
        BigDecimal shortfallAmount
) {
    public ReturnAssignmentForm(String returnReason) {
        this(returnReason, null);
    }
}
