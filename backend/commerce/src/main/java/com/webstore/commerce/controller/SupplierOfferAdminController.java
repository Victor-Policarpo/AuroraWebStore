package com.webstore.commerce.controller;

import com.webstore.commerce.dto.response.SupplierOfferAdminResponse;
import com.webstore.commerce.service.SupplierOfferQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/products/{productId}/supplier-offers")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('SCOPE_ADMIN')")
public class SupplierOfferAdminController {

    private final SupplierOfferQueryService queryService;

    @GetMapping
    public Page<SupplierOfferAdminResponse> findByProduct(
            @PathVariable UUID productId,
            @PageableDefault(size = 20, sort = "wholesalePrice") Pageable pageable) {
        return queryService.findByProduct(productId, pageable);
    }
}
