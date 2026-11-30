package com.webstore.commerce.dto.supplier;

public record SupplierSyncFailure(String supplierCode, Type type, String message) {

    public enum Type {
        COMMUNICATION,
        INVALID_RESPONSE,
        CONFIGURATION,
        PERSISTENCE,
        UNEXPECTED
    }
}
