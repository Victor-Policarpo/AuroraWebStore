package com.webstore.commerce.integration.suppliers.mock;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MockSupplierClientTest {

    @Test
    void mockSuppliersExposeDifferentPricesAndStockIncludingUnavailableOffer() {
        MockSupplierAClient supplierA = new MockSupplierAClient();
        MockSupplierBClient supplierB = new MockSupplierBClient();

        assertEquals("MOCK_A", supplierA.supplierCode());
        assertEquals("MOCK_B", supplierB.supplierCode());
        assertTrue(supplierA.fetchOffers().complete());
        assertTrue(supplierB.fetchOffers().complete());
        assertNotEquals(supplierA.fetchOffers().offers().getFirst().wholesalePrice(),
                supplierB.fetchOffers().offers().getFirst().wholesalePrice());
        assertEquals(0, supplierA.fetchOffers().offers().get(1).stockQuantity());
        assertTrue(supplierB.fetchOffers().offers().get(1).stockQuantity() > 0);
    }
}
