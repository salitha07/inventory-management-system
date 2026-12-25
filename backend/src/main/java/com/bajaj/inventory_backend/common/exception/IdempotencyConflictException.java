package com.bajaj.inventory_backend.common.exception;

public class IdempotencyConflictException extends RuntimeException {

    private final String idempotencyKey;
    private final String requestHash;

    public IdempotencyConflictException(
            String idempotencyKey,
            String requestHash,
            String message
    ) {
        super(message);
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }
}
