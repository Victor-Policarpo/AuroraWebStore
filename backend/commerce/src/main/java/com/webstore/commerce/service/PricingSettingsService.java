package com.webstore.commerce.service;

import com.webstore.commerce.dto.request.UpdatePricingSettingsRequest;
import com.webstore.commerce.dto.response.PricingSettingsResponse;
import com.webstore.commerce.entity.PricingSettings;
import com.webstore.commerce.exception.errors.BadRequestException;
import com.webstore.commerce.repository.PricingSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Service
public class PricingSettingsService {
    private static final short GLOBAL_SETTINGS_ID = 1;
    private static final BigDecimal DEFAULT_MARGIN = new BigDecimal("0.10000000");
    private static final BigDecimal MIN_MARGIN = BigDecimal.ZERO;
    private static final BigDecimal MAX_MARGIN = new BigDecimal("0.90000000");
    private static final int MARGIN_SCALE = 8;
    private final PricingSettingsRepository repository;
    private final ProductPricingService pricingService;

    public PricingSettingsService(PricingSettingsRepository repository, ProductPricingService pricingService) {
        this.repository = repository;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public PricingSettingsResponse get() {
        return repository.findById(GLOBAL_SETTINGS_ID)
                .map(this::response)
                .orElseGet(() -> new PricingSettingsResponse(DEFAULT_MARGIN, null));
    }

    @Transactional
    public PricingSettingsResponse update(UpdatePricingSettingsRequest request) {
        BigDecimal margin = validateMargin(request);
        PricingSettings settings = repository.findById(GLOBAL_SETTINGS_ID).orElseGet(() -> {
            PricingSettings created = new PricingSettings();
            created.setId(GLOBAL_SETTINGS_ID);
            return created;
        });
        settings.setMargin(margin.setScale(MARGIN_SCALE, RoundingMode.HALF_UP));
        settings.setUpdatedAt(Instant.now());
        PricingSettingsResponse updated = response(repository.save(settings));
        pricingService.repriceAllProducts();
        return updated;
    }

    private BigDecimal validateMargin(UpdatePricingSettingsRequest request) {
        if (request == null || request.margin() == null) {
            throw new BadRequestException("Margin is required.");
        }
        BigDecimal margin = request.margin();
        if (margin.compareTo(MIN_MARGIN) < 0 || margin.compareTo(MAX_MARGIN) > 0) {
            throw new BadRequestException("Margin must be between 0.00 and 0.90.");
        }
        if (margin.stripTrailingZeros().scale() > MARGIN_SCALE) {
            throw new BadRequestException("Margin must have at most 8 decimal places.");
        }
        return margin;
    }

    private PricingSettingsResponse response(PricingSettings settings) {
        return new PricingSettingsResponse(settings.getMargin(), settings.getUpdatedAt());
    }
}
