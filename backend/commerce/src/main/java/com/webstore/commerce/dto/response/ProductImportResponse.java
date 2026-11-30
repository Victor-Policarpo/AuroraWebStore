package com.webstore.commerce.dto.response;

import com.webstore.commerce.entity.enums.ProductStatus;

import java.util.List;
import java.util.UUID;

public record ProductImportResponse(UUID productId, Long igdbId, String name, ProductStatus status,
                                   List<String> categoriesAssociated, List<String> unmatchedGenres,
                                   int supplierOffersSaved, List<SupplierFailureResponse> supplierFailures,
                                   String steamFailure, String supplierSyncFailure) {
    public ProductImportResponse {
        supplierFailures = List.copyOf(supplierFailures);
    }

    public ProductImportResponse(UUID productId, Long igdbId, String name, ProductStatus status,
                                 List<String> categoriesAssociated, List<String> unmatchedGenres,
                                 int supplierOffersSaved, List<SupplierFailureResponse> supplierFailures,
                                 String steamFailure) {
        this(productId, igdbId, name, status, categoriesAssociated, unmatchedGenres, supplierOffersSaved,
                supplierFailures, steamFailure, null);
    }
}
