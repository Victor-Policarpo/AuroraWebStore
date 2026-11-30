package com.webstore.commerce.dto.supplier;

import java.util.List;

public record SupplierSyncResult(int offersSaved, int availableOffers, List<SupplierSyncFailure> failures) {

    public SupplierSyncResult(int offersSaved, List<SupplierSyncFailure> failures) {
        this(offersSaved, offersSaved, failures);
    }

    public SupplierSyncResult {
        failures = List.copyOf(failures);
    }
}
