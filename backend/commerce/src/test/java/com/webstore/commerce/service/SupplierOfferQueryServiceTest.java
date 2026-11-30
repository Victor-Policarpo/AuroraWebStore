package com.webstore.commerce.service;

import com.webstore.commerce.dto.response.SupplierOfferAdminResponse;
import com.webstore.commerce.entity.Supplier;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.exception.errors.ResourceNotFoundException;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierOfferQueryServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private SupplierOfferRepository offerRepository;

    private SupplierOfferQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new SupplierOfferQueryService(productRepository, offerRepository);
    }

    @Test
    void returnsPagedMappedOffersIncludingScaledCost() {
        UUID productId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(1, 2);

        Supplier supplierA = supplier("MOCK_A");
        Supplier supplierB = supplier("MOCK_B");
        SupplierOffer firstOffer = offer(supplierA, "570", "STEAM", "BR", 4590L, "BRL", 12, true);
        SupplierOffer secondOffer = offer(supplierB, "570", "STEAM", "GLOBAL", 1000L, "USD", 0, false);

        when(productRepository.existsById(productId)).thenReturn(true);
        when(offerRepository.findPageWithSupplierByProductId(productId, pageable))
                .thenReturn(new PageImpl<>(List.of(firstOffer, secondOffer), pageable, 5));

        Page<SupplierOfferAdminResponse> page = queryService.findByProduct(productId, pageable);

        assertEquals(1, page.getNumber());
        assertEquals(2, page.getSize());
        assertEquals(5, page.getTotalElements());
        assertEquals(3, page.getTotalPages());
        assertEquals(2, page.getContent().size());

        SupplierOfferAdminResponse first = page.getContent().get(0);
        assertEquals(firstOffer.getId(), first.id());
        assertEquals("MOCK_A", first.supplierCode());
        assertEquals("570", first.externalProductId());
        assertEquals("STEAM", first.platform());
        assertEquals("BR", first.region());
        assertEquals(new BigDecimal("45.90"), first.cost());
        assertEquals(2, first.cost().scale());
        assertEquals("BRL", first.currency());
        assertEquals(12, first.stockQuantity());
        assertTrue(first.active());

        SupplierOfferAdminResponse second = page.getContent().get(1);
        assertEquals(secondOffer.getId(), second.id());
        assertEquals("MOCK_B", second.supplierCode());
        assertEquals("570", second.externalProductId());
        assertEquals("STEAM", second.platform());
        assertEquals("GLOBAL", second.region());
        assertEquals(new BigDecimal("10.00"), second.cost());
        assertEquals(2, second.cost().scale());
        assertEquals("USD", second.currency());
        assertEquals(0, second.stockQuantity());
        assertFalse(second.active());

        verify(productRepository).existsById(productId);
        verify(offerRepository).findPageWithSupplierByProductId(productId, pageable);
    }

    @Test
    void returnsEmptyPageWhenProductExistsWithoutOffers() {
        UUID productId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);
        when(productRepository.existsById(productId)).thenReturn(true);
        when(offerRepository.findPageWithSupplierByProductId(productId, pageable))
                .thenReturn(Page.empty(pageable));

        Page<SupplierOfferAdminResponse> page = queryService.findByProduct(productId, pageable);

        assertTrue(page.isEmpty());
        assertEquals(0, page.getTotalElements());
        verify(offerRepository).findPageWithSupplierByProductId(productId, pageable);
    }

    @Test
    void throwsResourceNotFoundWhenProductDoesNotExist() {
        UUID productId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);
        when(productRepository.existsById(productId)).thenReturn(false);

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> queryService.findByProduct(productId, pageable));

        assertEquals("Product not found", exception.getMessage());
        verifyNoInteractions(offerRepository);
    }

    private Supplier supplier(String code) {
        Supplier supplier = new Supplier();
        supplier.setId(UUID.randomUUID());
        supplier.setCode(code);
        supplier.setActive(true);
        return supplier;
    }

    private SupplierOffer offer(
            Supplier supplier,
            String externalProductId,
            String platform,
            String region,
            long wholesalePrice,
            String currency,
            int stockQuantity,
            boolean active
    ) {
        SupplierOffer offer = new SupplierOffer();
        offer.setId(UUID.randomUUID());
        offer.setSupplier(supplier);
        offer.setExternalProductId(externalProductId);
        offer.setPlatform(platform);
        offer.setRegion(region);
        offer.setWholesalePrice(wholesalePrice);
        offer.setWholesaleCurrency(currency);
        offer.setStockQuantity(stockQuantity);
        offer.setActive(active);
        return offer;
    }
}
