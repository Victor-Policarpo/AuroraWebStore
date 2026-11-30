package com.webstore.commerce.service;

import com.webstore.commerce.dto.supplier.SupplierSyncFailure;
import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import com.webstore.commerce.entity.Product;
import com.webstore.commerce.entity.Supplier;
import com.webstore.commerce.entity.SupplierOffer;
import com.webstore.commerce.exception.errors.SupplierCommunicationException;
import com.webstore.commerce.integration.suppliers.client.SupplierClient;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferBatch;
import com.webstore.commerce.integration.suppliers.dto.SupplierOfferResponse;
import com.webstore.commerce.repository.ProductRepository;
import com.webstore.commerce.repository.SupplierOfferRepository;
import com.webstore.commerce.repository.SupplierRepository;
import jakarta.persistence.PersistenceException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionSystemException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    private static final ValidatorFactory VALIDATOR_FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

    @Mock private SupplierRepository supplierRepository;
    @Mock private ProductRepository productRepository;
    @Mock private SupplierOfferRepository offerRepository;
    @Mock private SupplierOfferPersistenceService persistenceService;
    @Mock private ProductPricingService pricingService;
    @Mock private SupplierClient client;

    private SupplierService service;

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    @BeforeEach
    void setUp() {
        when(client.supplierCode()).thenReturn("MOCK_A");
        service = service(List.of(client));
    }

    @Test
    void synchronizesValidOfferUsingSteamAppIdMatch() {
        Product product = product(570L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse response =
                new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(response));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("570", product.getId()), batch))
                .thenReturn(1);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(1, result.offersSaved());
        assertTrue(result.failures().isEmpty());
        verify(persistenceService).persistOffers(supplier.getId(), Map.of("570", product.getId()), batch);
    }

    @Test
    void validatesRequiredOfferFieldsAndRangesIncludingPositiveCost() {
        List<SupplierOfferResponse> invalidResponses = List.of(
                new SupplierOfferResponse(null, "STEAM", "BR", 1L, "BRL", 1),
                new SupplierOfferResponse(" ", "STEAM", "BR", 1L, "BRL", 1),
                new SupplierOfferResponse("1", null, "BR", 1L, "BRL", 1),
                new SupplierOfferResponse("1", "STEAM", null, 1L, "BRL", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", null, "BRL", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", -1L, "BRL", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", 0L, "BRL", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", 1L, null, 1),
                new SupplierOfferResponse("1", "STEAM", "BR", 1L, "US", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", 1L, "CAD", 1),
                new SupplierOfferResponse("1", "STEAM", "BR", 1L, "BRL", null),
                new SupplierOfferResponse("1", "STEAM", "BR", 1L, "BRL", -1)
        );

        for (SupplierOfferResponse response : invalidResponses) {
            assertFalse(VALIDATOR.validate(response).isEmpty(), "Expected validation error for " + response);
        }
        assertTrue(VALIDATOR.validate(new SupplierOfferResponse("1", "PC", "br", 1L, "BRL", 0)).isEmpty());
    }

    @Test
    void invalidResponseIsReportedAndNeverPersisted() {
        Supplier supplier = supplier("MOCK_A");
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of());
        when(client.fetchOffers()).thenReturn(SupplierOfferBatch.complete(
                List.of(new SupplierOfferResponse("570", "STEAM", "BR", 0L, "BRL", 8))));

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(SupplierSyncFailure.Type.INVALID_RESPONSE, result.failures().getFirst().type());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void missingClientForActiveSupplierIsReportedWithoutBlockingOtherSuppliers() {
        Supplier supplier = supplier("UNCONFIGURED");
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        service = service(List.of());

        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of());
        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(SupplierSyncFailure.Type.CONFIGURATION, result.failures().getFirst().type());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void doesNotQueryInactiveSuppliers() {
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of());
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of());

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertTrue(result.failures().isEmpty());
        verify(client, never()).fetchOffers();
        verifyNoInteractions(persistenceService);
    }

    @Test
    void supplierCommunicationFailurePreservesItsOffersAndDoesNotStopOtherSuppliers() {
        SupplierClient failedClient = mock(SupplierClient.class);
        when(failedClient.supplierCode()).thenReturn("MOCK_A");
        when(failedClient.fetchOffers()).thenThrow(new SupplierCommunicationException("network unavailable"));
        SupplierClient workingClient = mock(SupplierClient.class);
        when(workingClient.supplierCode()).thenReturn("MOCK_B");
        SupplierOfferResponse response =
                new SupplierOfferResponse("570", "STEAM", "BR", 5200L, "BRL", 3);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(response));
        when(workingClient.fetchOffers()).thenReturn(batch);

        Supplier failedSupplier = supplier("MOCK_A");
        Supplier workingSupplier = supplier("MOCK_B");
        Product product = product(570L);
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(failedSupplier, workingSupplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(persistenceService.persistOffers(workingSupplier.getId(), Map.of("570", product.getId()), batch))
                .thenReturn(1);
        service = service(List.of(failedClient, workingClient));

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(1, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals("MOCK_A", result.failures().getFirst().supplierCode());
        assertEquals(SupplierSyncFailure.Type.COMMUNICATION, result.failures().getFirst().type());
        verify(persistenceService, never()).persistOffers(eq(failedSupplier.getId()), anyMap(), any());
        verify(persistenceService).persistOffers(workingSupplier.getId(), Map.of("570", product.getId()), batch);
    }

    @Test
    void persistenceFailureForOneSupplierDoesNotAbortTheRemainingSuppliers() {
        SupplierClient failingClient = mock(SupplierClient.class);
        when(failingClient.supplierCode()).thenReturn("MOCK_A");
        SupplierOfferResponse responseA =
                new SupplierOfferResponse("570", "STEAM", "BR", 5200L, "BRL", 3);
        SupplierOfferBatch batchA = SupplierOfferBatch.complete(List.of(responseA));
        when(failingClient.fetchOffers()).thenReturn(batchA);

        SupplierClient workingClient = mock(SupplierClient.class);
        when(workingClient.supplierCode()).thenReturn("MOCK_B");
        SupplierOfferResponse responseB =
                new SupplierOfferResponse("570", "STEAM", "BR", 5100L, "BRL", 4);
        SupplierOfferBatch batchB = SupplierOfferBatch.complete(List.of(responseB));
        when(workingClient.fetchOffers()).thenReturn(batchB);

        Supplier failedSupplier = supplier("MOCK_A");
        Supplier workingSupplier = supplier("MOCK_B");
        Product product = product(570L);
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(failedSupplier, workingSupplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(persistenceService.persistOffers(failedSupplier.getId(), Map.of("570", product.getId()), batchA))
                .thenThrow(new DataIntegrityViolationException("concurrent upsert"));
        when(persistenceService.persistOffers(workingSupplier.getId(), Map.of("570", product.getId()), batchB))
                .thenReturn(1);
        service = service(List.of(failingClient, workingClient));

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(1, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals(SupplierSyncFailure.Type.PERSISTENCE, result.failures().getFirst().type());
        verify(persistenceService).persistOffers(workingSupplier.getId(), Map.of("570", product.getId()), batchB);
    }

    @Test
    void unexpectedRuntimeExceptionIsReportedAsUnexpectedFailureWithoutAborting() {
        Supplier supplier = supplier("MOCK_A");
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(client.fetchOffers()).thenThrow(new IllegalStateException("programming error"));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of());

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(SupplierSyncFailure.Type.UNEXPECTED, result.failures().getFirst().type());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void ignoresOffersWithoutMatchingProduct() {
        Supplier supplier = supplier("MOCK_A");
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product(1L)));
        SupplierOfferBatch batch = SupplierOfferBatch.complete(
                List.of(new SupplierOfferResponse("999", "STEAM", "BR", 100L, "BRL", 2)));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(eq(supplier.getId()), anyMap(), any())).thenReturn(0);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
    }

    @Test
    void synchronizesOnlyTheNewProductsSteamIdAndCountsAvailableOffers() {
        Product imported = product(730L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse matching = new SupplierOfferResponse("730", "STEAM", "BR", 3900L, "BRL", 5);
        SupplierOfferResponse unrelated = new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 8);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(matching, unrelated));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("730", imported.getId()), batch))
                .thenReturn(1);

        SupplierSyncResult result = service.synchronizeProduct(imported);

        assertEquals(1, result.offersSaved());
        assertEquals(1, result.availableOffers());
        verifyNoInteractions(productRepository);
        verify(persistenceService).persistOffers(supplier.getId(), Map.of("730", imported.getId()), batch);
    }

    @Test
    void doesNotCallSuppliersWithoutSteamAppId() {
        Product imported = new Product();
        imported.setId(UUID.randomUUID());
        SupplierSyncResult result = service.synchronizeProduct(imported);
        assertEquals(0, result.offersSaved());
        verifyNoInteractions(supplierRepository, persistenceService);
        verify(client, never()).fetchOffers();
    }

    @Test
    void deactivatingSupplierDisablesOffersAndRepricesAffectedProducts() {
        Supplier supplier = supplier("MOCK_A");
        Product first = product(1L);
        Product second = product(2L);
        SupplierOffer firstOffer = offer(first, supplier);
        SupplierOffer secondOffer = offer(second, supplier);
        when(supplierRepository.findById(supplier.getId())).thenReturn(Optional.of(supplier));
        when(offerRepository.findAllBySupplierIdAndActiveTrue(supplier.getId()))
                .thenReturn(List.of(firstOffer, secondOffer));

        service.deactivateSupplier(supplier.getId());

        assertFalse(supplier.isActive());
        assertFalse(firstOffer.isActive());
        assertFalse(secondOffer.isActive());
        verify(offerRepository).saveAll(List.of(firstOffer, secondOffer));
        verify(supplierRepository).save(supplier);
        verify(pricingService).repriceProducts(Set.of(first.getId(), second.getId()));
    }

    @Test
    void acceptsMultipleValidVariantsForSameExternalProductIdInSingleBatch() {
        Product product = product(570L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse brOffer =
                new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12);
        SupplierOfferResponse globalOffer =
                new SupplierOfferResponse("570", "STEAM", "GLOBAL", 1200L, "USD", 5);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(brOffer, globalOffer));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("570", product.getId()), batch))
                .thenReturn(2);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(2, result.offersSaved());
        assertEquals(2, result.availableOffers());
        assertTrue(result.failures().isEmpty());
        verify(persistenceService).persistOffers(supplier.getId(), Map.of("570", product.getId()), batch);
    }

    @Test
    void rejectsDuplicateOfferWithSameCompositeCommercialIdentityWithoutPersisting() {
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse first =
                new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12);
        SupplierOfferResponse duplicate =
                new SupplierOfferResponse(" 570 ", "pc", "br", 4200L, "brl", 4);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(first, duplicate));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product(570L)));
        when(client.fetchOffers()).thenReturn(batch);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals(SupplierSyncFailure.Type.INVALID_RESPONSE, result.failures().getFirst().type());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void batchContainingNullElementIsClassifiedAsInvalidResponse() {
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse valid =
                new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12);
        SupplierOfferBatch batch = SupplierOfferBatch.complete(Arrays.asList(valid, null));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product(570L)));
        when(client.fetchOffers()).thenReturn(batch);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals(SupplierSyncFailure.Type.INVALID_RESPONSE, result.failures().getFirst().type());
        verifyNoInteractions(persistenceService);
    }

    @Test
    void trimsExternalProductIdAndMatchesProduct() {
        Product product = product(570L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferResponse response =
                new SupplierOfferResponse("  570  ", "STEAM", "BR", 4500L, "BRL", 7);
        assertEquals("570", response.externalProductId());
        SupplierOfferBatch batch = SupplierOfferBatch.complete(List.of(response));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("570", product.getId()), batch))
                .thenReturn(1);

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(1, result.offersSaved());
        assertEquals(1, result.availableOffers());
        assertTrue(result.failures().isEmpty());
        verify(persistenceService).persistOffers(supplier.getId(), Map.of("570", product.getId()), batch);
    }

    @Test
    void classifiesPersistenceExceptionAsPersistenceFailure() {
        Product product = product(570L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferBatch batch = SupplierOfferBatch.complete(
                List.of(new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12)));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("570", product.getId()), batch))
                .thenThrow(new PersistenceException("entity manager failure"));

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals(SupplierSyncFailure.Type.PERSISTENCE, result.failures().getFirst().type());
    }

    @Test
    void classifiesTransactionExceptionAsPersistenceFailure() {
        Product product = product(570L);
        Supplier supplier = supplier("MOCK_A");
        SupplierOfferBatch batch = SupplierOfferBatch.complete(
                List.of(new SupplierOfferResponse("570", "STEAM", "BR", 4500L, "BRL", 12)));
        when(supplierRepository.findByActiveTrue()).thenReturn(List.of(supplier));
        when(productRepository.findAllBySteamAppIdIsNotNull()).thenReturn(List.of(product));
        when(client.fetchOffers()).thenReturn(batch);
        when(persistenceService.persistOffers(supplier.getId(), Map.of("570", product.getId()), batch))
                .thenThrow(new TransactionSystemException("could not commit JPA transaction"));

        SupplierSyncResult result = service.synchronizeOffers();

        assertEquals(0, result.offersSaved());
        assertEquals(1, result.failures().size());
        assertEquals(SupplierSyncFailure.Type.PERSISTENCE, result.failures().getFirst().type());
    }

    private SupplierService service(List<SupplierClient> clients) {
        return new SupplierService(supplierRepository, productRepository, offerRepository, persistenceService,
                pricingService, VALIDATOR, clients);
    }

    private Product product(long steamAppId) {
        Product product = new Product();
        product.setId(UUID.randomUUID());
        product.setSteamAppId(steamAppId);
        return product;
    }

    private Supplier supplier(String code) {
        Supplier supplier = new Supplier();
        supplier.setId(UUID.randomUUID());
        supplier.setCode(code);
        supplier.setActive(true);
        return supplier;
    }

    private SupplierOffer offer(Product product, Supplier supplier) {
        SupplierOffer offer = new SupplierOffer();
        offer.setProduct(product);
        offer.setSupplier(supplier);
        offer.setActive(true);
        return offer;
    }
}
