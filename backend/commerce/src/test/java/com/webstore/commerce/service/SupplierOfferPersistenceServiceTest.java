package com.webstore.commerce.service;

import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.Supplier;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import com.webstore.commerce.repository.SupplierRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierOfferPersistenceServiceTest {

    @Mock private SupplierOfferRepository offerRepository;
    @Mock private ProductRepository productRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private ProductPricingService pricingService;

    private static final String PLATFORM = "STEAM";
    private static final String REGION = "BR";
    private static final String CURRENCY = "BRL";

    @Test
    void createsOfferAssociatedWithProductAndSupplier() {
        SupplierOfferPersistenceService service = service();
        UUID productId = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        Product product = product(productId);
        Supplier supplier = supplier(supplierId);
        SupplierOfferResponse response = new SupplierOfferResponse("570", PLATFORM, REGION, 4500L, CURRENCY, 12);
        when(offerRepository.findByProductIdAndSupplierIdAndPlatformAndRegionAndWholesaleCurrency(
                productId, supplierId, PLATFORM, REGION, CURRENCY)).thenReturn(Optional.empty());
        when(productRepository.getReferenceById(productId)).thenReturn(product);
        when(supplierRepository.getReferenceById(supplierId)).thenReturn(supplier);
        when(offerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(1, service.persistOffers(supplierId, Map.of("570", productId),
                SupplierOfferBatch.complete(List.of(response))));

        var captor = org.mockito.ArgumentCaptor.forClass(SupplierOffer.class);
        verify(offerRepository).save(captor.capture());
        assertEquals(product, captor.getValue().getProduct());
        assertEquals(supplier, captor.getValue().getSupplier());
        assertEquals(4500L, captor.getValue().getWholesalePrice());
        assertEquals(12, captor.getValue().getStockQuantity());
        assertEquals(PLATFORM, captor.getValue().getPlatform());
        assertEquals(REGION, captor.getValue().getRegion());
    }

    @Test
    void updatesExistingOfferAndAcceptsValidZeroStock() {
        SupplierOfferPersistenceService service = service();
        UUID productId = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        SupplierOffer existing = new SupplierOffer();
        existing.setWholesalePrice(2000L);
        existing.setStockQuantity(5);
        SupplierOfferResponse response = new SupplierOfferResponse("730", PLATFORM, REGION, 3900L, CURRENCY, 0);
        when(offerRepository.findByProductIdAndSupplierIdAndPlatformAndRegionAndWholesaleCurrency(
                productId, supplierId, PLATFORM, REGION, CURRENCY)).thenReturn(Optional.of(existing));
        when(offerRepository.save(existing)).thenReturn(existing);

        assertEquals(1, service.persistOffers(supplierId, Map.of("730", productId),
                SupplierOfferBatch.complete(List.of(response))));

        assertEquals(3900L, existing.getWholesalePrice());
        assertEquals(0, existing.getStockQuantity());
        assertEquals("730", existing.getExternalProductId());
        assertFalse(existing.isActive(), "Zero-stock offers must not be active");
        verify(productRepository, never()).getReferenceById(any());
    }

    @Test
    void deactivatesMissingOffersOnlyWithinTheSynchronizedProductScopeWhenComplete() {
        SupplierOfferPersistenceService service = service();
        UUID supplierId = UUID.randomUUID();
        UUID scopedId = UUID.randomUUID();
        UUID unrelatedId = UUID.randomUUID();
        Supplier supplier = supplier(supplierId);
        Product scopedProduct = product(scopedId);
        Product unrelatedProduct = product(unrelatedId);
        SupplierOffer missing = offer(scopedProduct, supplier, "570");
        SupplierOffer outsideScope = offer(unrelatedProduct, supplier, "730");
        when(offerRepository.findAllBySupplierId(supplierId)).thenReturn(List.of(missing, outsideScope));

        SupplierOfferResponse unrelatedResponse =
                new SupplierOfferResponse("999", PLATFORM, REGION, 100L, CURRENCY, 1);
        service.persistOffers(supplierId, Map.of("570", scopedId),
                SupplierOfferBatch.complete(List.of(unrelatedResponse)));

        assertFalse(missing.isActive());
        assertTrue(outsideScope.isActive());
        verify(offerRepository).save(missing);
        verify(offerRepository, never()).save(outsideScope);
    }

    @Test
    void emptyCompleteResponseWithoutExplicitEmptyCataloguePreservesExistingOffers() {
        SupplierOfferPersistenceService service = service();
        UUID supplierId = UUID.randomUUID();
        UUID scopedId = UUID.randomUUID();
        SupplierOffer existing = offer(product(scopedId), supplier(supplierId), "570");
        when(offerRepository.findAllBySupplierId(supplierId)).thenReturn(List.of(existing));

        service.persistOffers(supplierId, Map.of("570", scopedId), SupplierOfferBatch.complete(List.of()));

        assertTrue(existing.isActive(), "A suspicious empty response must not deactivate existing offers");
        verify(offerRepository, never()).save(existing);
    }

    @Test
    void explicitlyConfirmedEmptyCatalogueCanDeactivateOffers() {
        SupplierOfferPersistenceService service = service();
        UUID supplierId = UUID.randomUUID();
        UUID scopedId = UUID.randomUUID();
        SupplierOffer existing = offer(product(scopedId), supplier(supplierId), "570");
        when(offerRepository.findAllBySupplierId(supplierId)).thenReturn(List.of(existing));

        service.persistOffers(supplierId, Map.of("570", scopedId), SupplierOfferBatch.confirmedEmptyCatalog());

        assertFalse(existing.isActive());
        verify(offerRepository).save(existing);
    }

    @Test
    void partialResponseNeverDeactivatesMissingOffers() {
        SupplierOfferPersistenceService service = service();
        UUID supplierId = UUID.randomUUID();
        UUID scopedId = UUID.randomUUID();
        SupplierOffer existing = offer(product(scopedId), supplier(supplierId), "570");
        when(offerRepository.findAllBySupplierId(supplierId)).thenReturn(List.of(existing));

        service.persistOffers(supplierId, Map.of("570", scopedId), SupplierOfferBatch.partial(List.of()));

        assertTrue(existing.isActive());
        verify(offerRepository, never()).save(existing);
    }

    private SupplierOfferPersistenceService service() {
        return new SupplierOfferPersistenceService(
                offerRepository, productRepository, supplierRepository, pricingService);
    }

    private Product product(UUID id) {
        Product product = new Product();
        product.setId(id);
        return product;
    }

    private Supplier supplier(UUID id) {
        Supplier supplier = new Supplier();
        supplier.setId(id);
        supplier.setActive(true);
        return supplier;
    }

    private SupplierOffer offer(Product product, Supplier supplier, String externalId) {
        SupplierOffer offer = new SupplierOffer();
        offer.setProduct(product);
        offer.setSupplier(supplier);
        offer.setExternalProductId(externalId);
        offer.setPlatform(PLATFORM);
        offer.setRegion(REGION);
        offer.setWholesaleCurrency(CURRENCY);
        offer.setActive(true);
        offer.setStockQuantity(5);
        return offer;
    }
}
