package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.common.exception.IdempotencyConflictException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ExchangeReturnOrchestrator {

    private final ReturnService returnService;
    private final SalesReturnRepository returnRepository;
    private final IdempotencyConflictResolver resolver;
    private final TransactionTemplate transactionTemplate;

    public ExchangeReturnOrchestrator(
            ReturnService returnService,
            SalesReturnRepository returnRepository,
            IdempotencyConflictResolver resolver,
            PlatformTransactionManager transactionManager
    ) {
        this.returnService = returnService;
        this.returnRepository = returnRepository;
        this.resolver = resolver;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public SalesReturnResponse createExchange(
            SalesReturnRequest request,
            String idempotencyKey
    ) {
        String normalizedKey =
                normalizeIdempotencyKey(idempotencyKey);
        String requestHash =
                returnService.calculateCanonicalRequestHash(
                        normalizedKey,
                        request
                );

        var existing =
                returnRepository.findByIdempotencyKey(normalizedKey);
        if (existing.isPresent()) {
            if (existing.get().getRequestHash() != null
                    && existing.get().getRequestHash().equalsIgnoreCase(requestHash)) {
                return returnService.mapToResponse(existing.get());
            }
            throw new IdempotencyConflictException(
                    normalizedKey,
                    requestHash,
                    "The idempotency key has already been used with a different request"
            );
        }

        try {
            return transactionTemplate.execute(
                    status -> returnService.createReturnInTransaction(
                            request,
                            normalizedKey,
                            requestHash
                    )
            );
        } catch (DataIntegrityViolationException ex) {
            if (isIdempotencyUniqueViolation(ex)) {
                return resolver.resolve(normalizedKey, requestHash);
            }
            throw ex;
        }
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Idempotency-Key is required for combined exchange returns"
            );
        }
        String trimmed = idempotencyKey.trim();
        if (trimmed.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Idempotency-Key is required for combined exchange returns"
            );
        }
        if (trimmed.length() > 64) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Idempotency-Key cannot exceed 64 characters"
            );
        }
        return trimmed;
    }

    private boolean isIdempotencyUniqueViolation(
            DataIntegrityViolationException ex
    ) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                if ("23505".equals(violation.getSQLState())
                        && "uq_sales_returns_idempotency_key"
                                .equals(violation.getConstraintName())) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
