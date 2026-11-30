package com.webstore.commerce.service;

import com.webstore.commerce.dto.supplier.SupplierSyncFailure;
import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierSyncSchedulerTest {

    @Mock
    private SupplierService supplierService;

    private SupplierSyncScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new SupplierSyncScheduler(supplierService);
    }

    @Test
    void delegatesScheduledSynchronizationWithoutFailures() {
        when(supplierService.synchronizeOffers())
                .thenReturn(new SupplierSyncResult(3, 2, List.of()));

        assertDoesNotThrow(() -> scheduler.synchronizeOffers());

        verify(supplierService).synchronizeOffers();
    }

    @Test
    void completesNormallyWhenSynchronizationReportsFailures() {
        SupplierSyncFailure failure = new SupplierSyncFailure(
                "MOCK_A", SupplierSyncFailure.Type.COMMUNICATION, "Supplier offer consultation failed");
        when(supplierService.synchronizeOffers())
                .thenReturn(new SupplierSyncResult(1, 1, List.of(failure)));

        assertDoesNotThrow(() -> scheduler.synchronizeOffers());

        verify(supplierService).synchronizeOffers();
    }

    @Test
    void swallowsUnexpectedRuntimeExceptionToProtectSchedulerThread() {
        when(supplierService.synchronizeOffers())
                .thenThrow(new IllegalStateException("database unavailable"));

        assertDoesNotThrow(() -> scheduler.synchronizeOffers());

        verify(supplierService).synchronizeOffers();
    }
}
