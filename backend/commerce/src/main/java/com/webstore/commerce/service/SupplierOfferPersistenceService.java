package com.webstore.commerce.service;

import com.webstore.commerce.domain.CommercialVocabulary;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import com.webstore.commerce.repository.SupplierRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class SupplierOfferPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(SupplierOfferPersistenceService.class);

    private final SupplierOfferRepository supplierOfferRepository;
    private final ProductRepository productRepository;
    private final SupplierRepository supplierRepository;
    private final ProductPricingService pricingService;

    public SupplierOfferPersistenceService(
            SupplierOfferRepository supplierOfferRepository,
            ProductRepository productRepository,
            SupplierRepository supplierRepository,
            ProductPricingService pricingService
    ) {
        this.supplierOfferRepository = supplierOfferRepository;
        this.productRepository = productRepository;
        this.supplierRepository = supplierRepository;
        this.pricingService = pricingService;
    }

    @Transactional
    public int persistOffers(UUID supplierId, Map<String, UUID> productIdsBySteamAppId, SupplierOfferBatch batch) {
        List<SupplierOfferResponse> responses = batch.offers();
        Set<OfferKey> returnedKeys = new HashSet<>();
        int savedOffers = 0;

        for (SupplierOfferResponse response : responses) {
            UUID productId = productIdsBySteamAppId.get(response.externalProductId());
            if (productId == null) {
                continue;
            }

            String platform = CommercialVocabulary.normalizePlatform(response.platform());
            String region = CommercialVocabulary.normalizeRegion(response.region());
            String currency = response.wholesaleCurrency().trim().toUpperCase(java.util.Locale.ROOT);

            SupplierOffer offer = supplierOfferRepository
                    .findByProductIdAndSupplierIdAndPlatformAndRegionAndWholesaleCurrency(
                            productId, supplierId, platform, region, currency)
                    .orElseGet(() -> newOffer(productId, supplierId));
            applyResponse(offer, response, platform, region, currency);
            supplierOfferRepository.save(offer);
            returnedKeys.add(new OfferKey(productId, response.externalProductId(), platform, region, currency));
            savedOffers++;
        }

        deactivateMissingOffers(supplierId, new HashSet<>(productIdsBySteamAppId.values()), returnedKeys, batch);

        Set<UUID> scopedProductIds = new HashSet<>(productIdsBySteamAppId.values());
        if (!scopedProductIds.isEmpty()) {
            pricingService.repriceProducts(scopedProductIds);
        }

        return savedOffers;
    }

    private void deactivateMissingOffers(UUID supplierId, Set<UUID> scopedProductIds,
                                         Set<OfferKey> returnedKeys, SupplierOfferBatch batch) {
        List<SupplierOffer> existingOffers = supplierOfferRepository.findAllBySupplierId(supplierId);
        List<SupplierOffer> scopedOffers = existingOffers.stream()
                .filter(offer -> scopedProductIds.contains(offer.getProduct().getId()))
                .toList();

        boolean emptyResponse = batch.offers().isEmpty();
        boolean canDeactivate = batch.complete()
                && (!emptyResponse || batch.explicitEmptyCatalog());

        if (emptyResponse && !batch.explicitEmptyCatalog()) {
            boolean hasActiveScopedOffers = scopedOffers.stream().anyMatch(SupplierOffer::isActive);
            if (hasActiveScopedOffers) {
                log.warn("Supplier {} returned an empty, non-confirmed catalogue for {} product(s). "
                                + "Existing offers were preserved.",
                        supplierId, scopedProductIds.size());
            }
        }

        if (!canDeactivate) {
            return;
        }

        for (SupplierOffer existing : scopedOffers) {
            OfferKey existingKey = new OfferKey(
                    existing.getProduct().getId(),
                    existing.getExternalProductId(),
                    CommercialVocabulary.normalizePlatform(existing.getPlatform()),
                    CommercialVocabulary.normalizeRegion(existing.getRegion()),
                    existing.getWholesaleCurrency()
            );
            if (!returnedKeys.contains(existingKey)) {
                existing.setActive(false);
                supplierOfferRepository.save(existing);
            }
        }
    }

    private SupplierOffer newOffer(UUID productId, UUID supplierId) {
        SupplierOffer offer = new SupplierOffer();
        offer.setProduct(productRepository.getReferenceById(productId));
        offer.setSupplier(supplierRepository.getReferenceById(supplierId));
        return offer;
    }

    private void applyResponse(SupplierOffer offer, SupplierOfferResponse response,
                               String platform, String region, String currency) {
        offer.setExternalProductId(response.externalProductId());
        offer.setPlatform(platform);
        offer.setRegion(region);
        offer.setWholesalePrice(response.wholesalePrice());
        offer.setWholesaleCurrency(currency);
        offer.setStockQuantity(response.stockQuantity());
        offer.setActive(response.stockQuantity() > 0);
    }

    private record OfferKey(UUID productId, String externalProductId,
                            String platform, String region, String currency) {
    }
}
