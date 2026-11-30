package com.webstore.commerce.service;

import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.suppliers.sync.enabled", havingValue = "true", matchIfMissing = true)
public class SupplierSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(SupplierSyncScheduler.class);

    private final SupplierService supplierService;

    public SupplierSyncScheduler(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @Scheduled(cron = "${app.suppliers.sync.cron:0 0 3 * * *}")
    public void synchronizeOffers() {
        try {
            SupplierSyncResult result = supplierService.synchronizeOffers();
            log.info("Scheduled supplier synchronization finished: {} offers saved, {} available, {} failure(s).",
                    result.offersSaved(), result.availableOffers(), result.failures().size());
        } catch (RuntimeException exception) {
            log.error("Scheduled supplier synchronization failed unexpectedly.", exception);
        }
    }
}
