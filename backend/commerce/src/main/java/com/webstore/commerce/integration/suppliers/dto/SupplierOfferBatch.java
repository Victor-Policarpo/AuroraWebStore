package com.webstore.commerce.integration.suppliers.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of a supplier catalogue consultation.
 *
 * @param offers              offers returned by the supplier
 * @param complete            {@code true} when the response is a complete snapshot
 *                            of the supplier catalogue and missing offers may be
 *                            deactivated
 * @param explicitEmptyCatalog {@code true} only when the supplier explicitly
 *                            confirms that an empty catalogue is valid. This
 *                            distinguishes a legitimate empty catalogue from an
 *                            empty response caused by a failure.
 */
public record SupplierOfferBatch(
        List<SupplierOfferResponse> offers,
        boolean complete,
        boolean explicitEmptyCatalog
) {

    public SupplierOfferBatch {
        offers = offers == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(offers));
    }

    public SupplierOfferBatch(List<SupplierOfferResponse> offers, boolean complete) {
        this(offers, complete, false);
    }

    public static SupplierOfferBatch complete(List<SupplierOfferResponse> offers) {
        return new SupplierOfferBatch(offers, true, false);
    }

    public static SupplierOfferBatch partial(List<SupplierOfferResponse> offers) {
        return new SupplierOfferBatch(offers, false, false);
    }

    public static SupplierOfferBatch confirmedEmptyCatalog() {
        return new SupplierOfferBatch(List.of(), true, true);
    }
}
