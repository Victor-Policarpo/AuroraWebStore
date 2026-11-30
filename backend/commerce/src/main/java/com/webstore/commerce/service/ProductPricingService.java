package com.webstore.commerce.service;

import com.webstore.commerce.domain.CommercialVocabulary;
import com.webstore.commerce.entity.PricingSettings;
import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.entity.enums.ProductStatus;
import com.webstore.commerce.exception.errors.BadRequestException;
import com.webstore.commerce.repository.PricingSettingsRepository;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductPricingService {
    private static final Set<String> CURRENCIES = Set.of("BRL", "USD", "EUR");
    private static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;
    private static final short GLOBAL_SETTINGS_ID = 1;
    private static final BigDecimal DEFAULT_MARGIN = new BigDecimal("0.10000000");

    private final ProductRepository productRepository;
    private final SupplierOfferRepository offerRepository;
    private final PricingSettingsRepository settingsRepository;

    public ProductPricingService(ProductRepository productRepository, SupplierOfferRepository offerRepository,
                                 PricingSettingsRepository settingsRepository) {
        this.productRepository = productRepository;
        this.offerRepository = offerRepository;
        this.settingsRepository = settingsRepository;
    }

    @Transactional
    public void repriceProducts(Set<UUID> productIds) {
        PricingSettings settings = getOrCreateSettings();
        for (UUID id : productIds) {
            productRepository.findById(id).ifPresent(product -> reprice(product, settings.getMargin(), true));
        }
    }

    @Transactional
    public void repriceAllProducts() {
        PricingSettings settings = getOrCreateSettings();
        productRepository.findAll().forEach(product -> reprice(product, settings.getMargin(), false));
    }

    @Transactional
    public void activateManually(Product product) {
        if (!hasCommercialIdentity(product)) {
            throw new BadRequestException("Platform, region and a valid sale currency are required to activate a product");
        }
        PricingSettings settings = getOrCreateSettings();
        SupplierOffer cheapest = findCheapestEligible(product);
        if (cheapest == null) {
            throw new BadRequestException("An eligible in-stock supplier offer is required to activate a product");
        }
        product.setBasePrice(sellingPriceMinorUnits(cheapest.getWholesalePrice(), settings.getMargin()));
        product.setStatus(ProductStatus.ACTIVE);
        productRepository.save(product);
    }

    @Transactional(readOnly = true)
    public boolean hasEligibleOffer(Product product) {
        return findCheapestEligible(product) != null;
    }

    public boolean hasCommercialIdentity(Product product) {
        return CommercialVocabulary.hasPlatform(product.getPlatform())
                && CommercialVocabulary.hasRegion(product.getRegion())
                && product.getBaseCurrency() != null
                && CURRENCIES.contains(product.getBaseCurrency().trim().toUpperCase(java.util.Locale.ROOT));
    }

    private void reprice(Product product, BigDecimal margin, boolean synchronizeAvailability) {
        if (product.getStatus() == ProductStatus.INACTIVE) {
            return;
        }

        if (product.getStatus() == ProductStatus.DRAFT) {
            return;
        }

        if (!hasCommercialIdentity(product)) {
            product.setBasePrice(null);
            product.setStatus(ProductStatus.DRAFT);
            productRepository.save(product);
            return;
        }

        SupplierOffer cheapest = findCheapestEligible(product);
        if (cheapest == null) {
            if (!synchronizeAvailability) {
                return;
            }
            product.setBasePrice(null);
            product.setStatus(ProductStatus.OUT_OF_STOCK);
            productRepository.save(product);
            return;
        }

        product.setBasePrice(sellingPriceMinorUnits(cheapest.getWholesalePrice(), margin));
        product.setStatus(ProductStatus.ACTIVE);
        productRepository.save(product);
    }

    private SupplierOffer findCheapestEligible(Product product) {
        List<SupplierOffer> eligible = offerRepository.findAllByProductIdWithSupplier(product.getId()).stream()
                .filter(SupplierOffer::isActive)
                .filter(offer -> offer.getSupplier() != null && offer.getSupplier().isActive())
                .filter(offer -> offer.getStockQuantity() != null && offer.getStockQuantity() > 0)
                .filter(offer -> CommercialVocabulary.platformMatches(offer.getPlatform(), product.getPlatform()))
                .filter(offer -> CommercialVocabulary.regionMatches(offer.getRegion(), product.getRegion()))
                .filter(offer -> CommercialVocabulary.sameCurrency(offer.getWholesaleCurrency(), product.getBaseCurrency()))
                .toList();
        return eligible.stream().min(Comparator.comparing(SupplierOffer::getWholesalePrice)).orElse(null);
    }

    private PricingSettings getOrCreateSettings() {
        return settingsRepository.findById(GLOBAL_SETTINGS_ID).orElseGet(() -> {
            PricingSettings settings = new PricingSettings();
            settings.setId(GLOBAL_SETTINGS_ID);
            settings.setMargin(DEFAULT_MARGIN);
            settings.setUpdatedAt(Instant.now());
            return settingsRepository.save(settings);
        });
    }

    static long sellingPriceMinorUnits(long costMinorUnits, BigDecimal margin) {
        BigDecimal cost = BigDecimal.valueOf(costMinorUnits, 2);
        BigDecimal price = cost.divide(BigDecimal.ONE.subtract(margin), 2, MONEY_ROUNDING);
        return price.movePointRight(2).longValueExact();
    }
}
