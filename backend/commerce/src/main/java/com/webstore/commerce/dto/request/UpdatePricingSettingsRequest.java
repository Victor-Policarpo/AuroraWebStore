package com.webstore.commerce.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdatePricingSettingsRequest(
        @NotNull
        @DecimalMin(value = "0")
        @DecimalMax(value = "0.90000000",
                message = "Margin must not exceed the safe business ceiling of 0.90000000.")
        @Digits(integer = 1, fraction = 8)
        BigDecimal margin
) {
}
