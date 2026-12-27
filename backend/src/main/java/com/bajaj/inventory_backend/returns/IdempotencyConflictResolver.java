package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.common.exception.IdempotencyConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdempotencyConflictResolver {

    private final SalesReturnRepository returnRepository;
    private final ReturnService returnService;

    public IdempotencyConflictResolver(
            SalesReturnRepository returnRepository,
            ReturnService returnService
    ) {
        this.returnRepository = returnRepository;
        this.returnService = returnService;
    }

    @Transactional(readOnly = true)
    public SalesReturnResponse resolve(
            String idempotencyKey,
            String requestHash
    ) {
        SalesReturn existing = returnRepository
                .findByIdempotencyKey(idempotencyKey)
                .orElseThrow(() -> new IdempotencyConflictException(
                        idempotencyKey,
                        requestHash,
                        "The idempotency key conflict could not be resolved"
                ));

        if (existing.getRequestHash() == null
                || !existing.getRequestHash().equalsIgnoreCase(requestHash)) {
            throw new IdempotencyConflictException(
                    idempotencyKey,
                    requestHash,
                    "The idempotency key has already been used with a different request"
            );
        }

        return returnService.mapToResponse(existing);
    }
}
