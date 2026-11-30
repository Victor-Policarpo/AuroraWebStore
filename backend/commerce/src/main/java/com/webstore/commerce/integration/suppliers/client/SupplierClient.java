package com.webstore.commerce.integration.suppliers.client;

import com.webstore.commerce.exception.errors.SupplierCommunicationException;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;

public interface SupplierClient {

    String supplierCode();

    /**
     * @return a batch describing whether the response is a complete catalogue
     *         snapshot and whether an empty catalogue was explicitly confirmed
     * @throws SupplierCommunicationException when an expected supplier communication failure occurs
     */
    SupplierOfferBatch fetchOffers();
}
