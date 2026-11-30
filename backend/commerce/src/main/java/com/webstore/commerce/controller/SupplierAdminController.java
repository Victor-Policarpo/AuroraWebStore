package com.webstore.commerce.controller;

import com.webstore.commerce.dto.supplier.SupplierSyncResult;
import com.webstore.commerce.service.SupplierService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/suppliers")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('SCOPE_ADMIN')")
public class SupplierAdminController {

    private final SupplierService supplierService;

    @PostMapping("/sync")
    public ResponseEntity<SupplierSyncResult> synchronize() {
        return ResponseEntity.status(HttpStatus.OK).body(supplierService.synchronizeOffers());
    }
}
