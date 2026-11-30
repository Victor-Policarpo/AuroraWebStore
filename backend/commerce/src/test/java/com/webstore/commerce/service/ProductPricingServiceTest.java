package com.webstore.commerce.service;

import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.PricingSettings;
import com.webstore.commerce.entity.Supplier;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.entity.enums.ProductStatus;
import com.webstore.commerce.repository.PricingSettingsRepository;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductPricingServiceTest {
    private final ProductRepository products = mock(ProductRepository.class);
    private final SupplierOfferRepository offers = mock(SupplierOfferRepository.class);
    private final PricingSettingsRepository settings = mock(PricingSettingsRepository.class);
    private final ProductPricingService service = new ProductPricingService(products, offers, settings);

    @Test
    void choosesLowestCompatibleSameCurrencyOfferAndCalculatesGrossMargin() {
        Product product = product(ProductStatus.OUT_OF_STOCK);
        SupplierOffer usd = offer(product, 1_000, "USD", "Steam", "BR");
        SupplierOffer expensive = offer(product, 10_000, "BRL", "Steam", "BR");
        SupplierOffer cheapest = offer(product, 9_000, "BRL", "Steam", "BR");
        SupplierOffer wrongRegion = offer(product, 100, "BRL", "Steam", "US");
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of(usd, expensive, cheapest, wrongRegion));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertEquals(10_000L, product.getBasePrice());
        assertEquals("BRL", product.getBaseCurrency());
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    @Test
    void matchesPcAndSteamAsTheSameCommercialPlatform() {
        Product product = product(ProductStatus.OUT_OF_STOCK);
        SupplierOffer offer = offer(product, 10_000, "BRL", "PC", "BR");
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of(offer));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertEquals(11_111L, product.getBasePrice());
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    @Test
    void ignoresOffersFromInactiveSuppliers() {
        Product product = product(ProductStatus.ACTIVE);
        product.setBasePrice(12_000L);
        SupplierOffer offer = offer(product, 10_000, "BRL", "Steam", "BR");
        offer.getSupplier().setActive(false);
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of(offer));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertNull(product.getBasePrice());
        assertEquals(ProductStatus.OUT_OF_STOCK, product.getStatus());
    }

    @Test
    void filtersOutInactiveAndZeroStockOffersWhenSelectingCheapestEligible() {
        Product product = product(ProductStatus.OUT_OF_STOCK);
        SupplierOffer inactiveOffer = offer(product, 1_000, "BRL", "Steam", "BR");
        inactiveOffer.setActive(false);
        SupplierOffer zeroStockOffer = offer(product, 2_000, "BRL", "Steam", "BR");
        zeroStockOffer.setStockQuantity(0);
        SupplierOffer eligibleOffer = offer(product, 9_000, "BRL", "Steam", "BR");
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId()))
                .thenReturn(List.of(inactiveOffer, zeroStockOffer, eligibleOffer));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertEquals(10_000L, product.getBasePrice());
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    @Test
    void doesNotTreatGlobalAsAWildcardRegion() {
        Product product = product(ProductStatus.OUT_OF_STOCK);
        SupplierOffer offer = offer(product, 10_000, "BRL", "Steam", "GLOBAL");
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of(offer));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertNull(product.getBasePrice());
        assertEquals(ProductStatus.OUT_OF_STOCK, product.getStatus());
    }

    @Test
    void bootstrapsPricingSettingsWhenTheGlobalRowIsMissing() {
        Product product = product(ProductStatus.OUT_OF_STOCK);
        SupplierOffer offer = offer(product, 10_000, "BRL", "Steam", "BR");
        when(settings.findById((short) 1)).thenReturn(Optional.empty());
        when(settings.save(any(PricingSettings.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of(offer));

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertEquals(11_111L, product.getBasePrice());
        assertEquals(ProductStatus.ACTIVE, product.getStatus());
    }

    @Test
    void roundsFinalMonetaryAmountHalfUpToTwoDecimals() {
        assertEquals(111L, ProductPricingService.sellingPriceMinorUnits(100, new BigDecimal("0.10")));
        assertEquals(100L, ProductPricingService.sellingPriceMinorUnits(90, new BigDecimal("0.10")));
    }

    @Test
    void marksCompleteProductOutOfStockAndClearsStalePriceWhenNoOfferIsEligible() {
        Product product = product(ProductStatus.ACTIVE);
        product.setBasePrice(12_000L);
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        when(offers.findAllByProductIdWithSupplier(product.getId())).thenReturn(List.of());

        service.repriceProducts(java.util.Set.of(product.getId()));

        assertNull(product.getBasePrice());
        assertEquals(ProductStatus.OUT_OF_STOCK, product.getStatus());
    }

    @Test
    void doesNotActivateDraftOrManuallyInactiveProducts() {
        Product draft = product(ProductStatus.DRAFT);
        Product inactive = product(ProductStatus.INACTIVE);
        when(settings.findById((short) 1)).thenReturn(Optional.of(settings("0.10")));
        when(products.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(products.findById(inactive.getId())).thenReturn(Optional.of(inactive));
        when(offers.findAllByProductIdWithSupplier(draft.getId())).thenReturn(List.of());

        service.repriceProducts(java.util.Set.of(draft.getId(), inactive.getId()));

        assertEquals(ProductStatus.DRAFT, draft.getStatus());
        assertEquals(ProductStatus.INACTIVE, inactive.getStatus());
    }

    private Product product(ProductStatus status) {
        Product product = new Product();
        product.setId(UUID.randomUUID());
        product.setPlatform("Steam");
        product.setRegion("BR");
        product.setBaseCurrency("BRL");
        product.setStatus(status);
        return product;
    }

    private SupplierOffer offer(Product product, long cost, String currency, String platform, String region) {
        SupplierOffer offer = new SupplierOffer();
        offer.setProduct(product);
        offer.setSupplier(supplier());
        offer.setWholesalePrice(cost);
        offer.setWholesaleCurrency(currency);
        offer.setPlatform(platform);
        offer.setRegion(region);
        offer.setStockQuantity(5);
        offer.setActive(true);
        return offer;
    }

    private Supplier supplier() {
        Supplier supplier = new Supplier();
        supplier.setId(UUID.randomUUID());
        supplier.setName("Mock Supplier");
        supplier.setCode("MOCK");
        supplier.setActive(true);
        return supplier;
    }

    private PricingSettings settings(String margin) {
        PricingSettings result = new PricingSettings();
        result.setMargin(new BigDecimal(margin));
        return result;
    }
}
