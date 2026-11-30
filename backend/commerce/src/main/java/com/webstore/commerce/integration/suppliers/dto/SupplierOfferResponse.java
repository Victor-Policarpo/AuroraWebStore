package com.webstore.commerce.integration.suppliers.dto;

import com.webstore.commerce.domain.CommercialVocabulary;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Offer returned by a supplier integration.
 *
 * <p>Platform and region are explicit contract fields. The legacy four-argument
 * constructor was removed so a supplier can never silently declare
 * {@code Steam}/{@code BR} for a different platform or region.</p>
 */
public record SupplierOfferResponse(
        @NotBlank @Size(max = 100)
        String externalProductId,
        @NotBlank @Size(max = 100)
        String platform,
        @NotBlank @Size(max = 100)
        String region,
        @NotNull @Positive
        Long wholesalePrice,
        @NotBlank @Size(min = 3, max = 3) @Pattern(regexp = "BRL|USD|EUR")
        String wholesaleCurrency,
        @NotNull @PositiveOrZero
        Integer stockQuantity
) {
    public SupplierOfferResponse {
        externalProductId = externalProductId == null ? null : externalProductId.trim();
        platform = CommercialVocabulary.normalizePlatform(platform);
        region = CommercialVocabulary.normalizeRegion(region);
        wholesaleCurrency = wholesaleCurrency == null
                ? null
                : wholesaleCurrency.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
