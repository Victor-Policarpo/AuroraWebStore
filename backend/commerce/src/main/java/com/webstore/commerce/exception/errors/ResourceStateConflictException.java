package com.webstore.commerce.exception.errors;

/**
 * Business conflict between the requested state transition and the current
 * state of the resource. Mapped to HTTP 409 Conflict.
 */
public class ResourceStateConflictException extends RuntimeException {

    public ResourceStateConflictException(String message) {
        super(message);
    }
}
