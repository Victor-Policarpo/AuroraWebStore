package com.webstore.commerce.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record PricingSettingsResponse(BigDecimal margin, Instant updatedAt) {
}
