package com.webstore.commerce.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record SupplierOfferAdminResponse(
        UUID id, String supplierCode, String externalProductId, String platform, String region,
        BigDecimal cost, String currency, int stockQuantity, boolean active
) { }
