package com.webstore.commerce.service;

import com.webstore.commerce.domain.CommercialVocabulary;
import com.webstore.commerce.dto.supplier.SupplierSyncFailure;
import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.Supplier;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.exception.errors.ResourceNotFoundException;
import com.webstore.commerce.exception.errors.SupplierCommunicationException;
import com.webstore.commerce.integration.suppliers.client.SupplierClient;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import com.webstore.commerce.repository.SupplierRepository;
import jakarta.persistence.PersistenceException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SupplierService {

    private static final Logger log = LoggerFactory.getLogger(SupplierService.class);

    private final SupplierRepository supplierRepository;
    private final ProductRepository productRepository;
    private final SupplierOfferRepository offerRepository;
    private final SupplierOfferPersistenceService persistenceService;
    private final ProductPricingService pricingService;
    private final Validator validator;
    private final Map<String, SupplierClient> clientsByCode;

    public SupplierService(
            SupplierRepository supplierRepository,
            ProductRepository productRepository,
            SupplierOfferRepository offerRepository,
            SupplierOfferPersistenceService persistenceService,
            ProductPricingService pricingService,
            Validator validator,
            List<SupplierClient> supplierClients
    ) {
        this.supplierRepository = supplierRepository;
        this.productRepository = productRepository;
        this.offerRepository = offerRepository;
        this.persistenceService = persistenceService;
        this.pricingService = pricingService;
        this.validator = validator;
        this.clientsByCode = supplierClients.stream().collect(Collectors.toUnmodifiableMap(
                SupplierClient::supplierCode, Function.identity()));
    }

    public SupplierSyncResult synchronizeOffers() {
        List<Supplier> activeSuppliers = supplierRepository.findByActiveTrue();

        Map<String, UUID> productIdsBySteamAppId = productRepository.findAllBySteamAppIdIsNotNull()
                .stream()
                .collect(Collectors.toUnmodifiableMap(
                        product -> String.valueOf(product.getSteamAppId()), Product::getId));

        return synchronize(activeSuppliers, productIdsBySteamAppId);
    }

    public SupplierSyncResult synchronizeProduct(Product product) {
        if (product.getSteamAppId() == null) return new SupplierSyncResult(0, List.of());
        List<Supplier> activeSuppliers = supplierRepository.findByActiveTrue();
        return synchronize(activeSuppliers, Map.of(String.valueOf(product.getSteamAppId()), product.getId()));
    }

    /**
     * Deactivates a supplier and all of its active offers in a single batch, then
     * reprices every affected product so prices never keep using an inactive
     * supplier.
     */
    @Transactional
    public void deactivateSupplier(UUID supplierId) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found"));

        List<SupplierOffer> activeOffers = offerRepository.findAllBySupplierIdAndActiveTrue(supplierId);
        Set<UUID> affectedProductIds = new HashSet<>();
        for (SupplierOffer offer : activeOffers) {
            offer.setActive(false);
            affectedProductIds.add(offer.getProduct().getId());
        }
        offerRepository.saveAll(activeOffers);

        supplier.setActive(false);
        supplierRepository.save(supplier);

        if (!affectedProductIds.isEmpty()) {
            pricingService.repriceProducts(affectedProductIds);
        }
    }

    private SupplierSyncResult synchronize(List<Supplier> activeSuppliers, Map<String, UUID> productIdsBySteamAppId) {
        List<SupplierSyncFailure> failures = new ArrayList<>();
        int savedOffers = 0;
        int availableOffers = 0;

        for (Supplier supplier : activeSuppliers) {
            String supplierCode = supplier.getCode();
            try {
                SupplierClient client = clientsByCode.get(supplierCode);
                if (client == null) {
                    failures.add(new SupplierSyncFailure(supplierCode, SupplierSyncFailure.Type.CONFIGURATION,
                            "No client is configured for this supplier"));
                    continue;
                }

                SupplierOfferBatch batch = client.fetchOffers();
                if (batch == null) {
                    failures.add(new SupplierSyncFailure(supplierCode,
                            SupplierSyncFailure.Type.INVALID_RESPONSE, "Supplier response must not be null"));
                    continue;
                }

                List<String> validationErrors = validateResponses(batch.offers());
                if (!validationErrors.isEmpty()) {
                    log.warn("Supplier {} returned invalid offer data: {}", supplierCode, validationErrors);
                    failures.add(new SupplierSyncFailure(supplierCode,
                            SupplierSyncFailure.Type.INVALID_RESPONSE, String.join("; ", validationErrors)));
                    continue;
                }

                savedOffers += persistenceService.persistOffers(supplier.getId(), productIdsBySteamAppId, batch);
                availableOffers += (int) batch.offers().stream()
                        .filter(response -> response.stockQuantity() > 0
                                && productIdsBySteamAppId.containsKey(response.externalProductId()))
                        .count();
            } catch (SupplierCommunicationException exception) {
                log.warn("Unable to synchronize offers from supplier {}. Existing offers were preserved.",
                        supplierCode, exception);
                failures.add(new SupplierSyncFailure(supplierCode,
                        SupplierSyncFailure.Type.COMMUNICATION, "Supplier offer consultation failed"));
            } catch (DataAccessException | TransactionException | PersistenceException exception) {
                log.error("Unable to persist offers from supplier {}. Other suppliers will still be synchronized.",
                        supplierCode, exception);
                failures.add(new SupplierSyncFailure(supplierCode,
                        SupplierSyncFailure.Type.PERSISTENCE, "Supplier offer persistence failed"));
            } catch (RuntimeException exception) {
                log.error("Unexpected failure while synchronizing supplier {}. "
                        + "Other suppliers will still be synchronized.", supplierCode, exception);
                failures.add(new SupplierSyncFailure(supplierCode,
                        SupplierSyncFailure.Type.UNEXPECTED, "Unexpected supplier synchronization failure"));
            }
        }

        return new SupplierSyncResult(savedOffers, availableOffers, failures);
    }

    private List<String> validateResponses(List<SupplierOfferResponse> responses) {
        List<String> errors = new ArrayList<>();
        Set<OfferIdentityKey> seenOffers = new HashSet<>();
        for (int index = 0; index < responses.size(); index++) {
            SupplierOfferResponse response = responses.get(index);
            if (response == null) {
                errors.add("Offer at index " + index + " must not be null");
                continue;
            }

            for (ConstraintViolation<SupplierOfferResponse> violation : validator.validate(response)) {
                errors.add("Offer at index " + index + ": " + violation.getPropertyPath()
                        + " " + violation.getMessage());
            }

            String externalProductId = response.externalProductId() == null ? null : response.externalProductId().trim();
            String platform = CommercialVocabulary.normalizePlatform(response.platform());
            String region = CommercialVocabulary.normalizeRegion(response.region());
            String currency = response.wholesaleCurrency() == null
                    ? null
                    : response.wholesaleCurrency().trim().toUpperCase(Locale.ROOT);
            if (externalProductId != null && !externalProductId.isEmpty()
                    && platform != null && region != null && currency != null && !currency.isEmpty()) {
                OfferIdentityKey identityKey = new OfferIdentityKey(externalProductId, platform, region, currency);
                if (!seenOffers.add(identityKey)) {
                    errors.add("Offer at index " + index
                            + ": duplicate offer for (externalProductId, platform, region, wholesaleCurrency)");
                }
            }
        }
        return errors;
    }

    private record OfferIdentityKey(String externalProductId, String platform, String region, String currency) {
    }
}
