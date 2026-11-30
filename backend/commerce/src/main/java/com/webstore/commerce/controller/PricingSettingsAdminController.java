package com.webstore.commerce.controller;

import com.webstore.commerce.dto.request.UpdatePricingSettingsRequest;
import com.webstore.commerce.dto.response.PricingSettingsResponse;
import com.webstore.commerce.service.PricingSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/v1/admin/settings/pricing")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('SCOPE_ADMIN')")
public class PricingSettingsAdminController {
    private final PricingSettingsService service;

    @GetMapping
    public PricingSettingsResponse get() {
        return service.get();
    }

    @PutMapping
    public PricingSettingsResponse update(@Valid @RequestBody UpdatePricingSettingsRequest request) {
        return service.update(request);
    }
}
