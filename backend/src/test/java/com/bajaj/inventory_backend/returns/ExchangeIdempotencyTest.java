package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.SalesRepository;
import com.bajaj.inventory_backend.sales.SalesService;
import com.bajaj.inventory_backend.common.exception.IdempotencyConflictException;
import org.hibernate.exception.ConstraintViolationException;
import org.mockito.InOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.sql.SQLException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExchangeIdempotencyTest {

    @Mock
    private SalesReturnRepository returnRepository;

    @Mock
    private SalesReturnItemRepository returnItemRepository;

    @Mock
    private SalesRepository salesRepository;

    @Mock
    private ReturnActorResolver actorResolver;

    @Mock
    private ReturnInventoryService returnInventoryService;

    @Mock
    private SalesService salesService;

    @Mock
    private SalesReturnSettlementRepository settlementRepository;

    @Mock
    private ExchangeOriginalCreditCalculator originalCreditCalculator;

    @Mock
    private PlatformTransactionManager transactionManager;

    private ReturnService returnService;
    private ExchangeReturnOrchestrator exchangeReturnOrchestrator;

    @BeforeEach
    void setUp() {
        returnService = new ReturnService(
                returnRepository,
                returnItemRepository,
                salesRepository,
                actorResolver,
                returnInventoryService,
                salesService,
                settlementRepository,
                originalCreditCalculator,
                Clock.fixed(
                        Instant.parse("2026-11-27T09:49:00Z"),
                        ZoneOffset.UTC
                )
        );
        exchangeReturnOrchestrator = new ExchangeReturnOrchestrator(
                returnService,
                returnRepository,
                new IdempotencyConflictResolver(
                        returnRepository,
                        returnService
                ),
                transactionManager
        );
    }

    @Test
    void identicalRetryReturnsExistingResponseBeforeQuantityValidation() {
        SalesReturnRequest request = exchangeRequest();
        String hash = returnService.calculateCanonicalRequestHash(
                "EXCHANGE-KEY-1",
                request
        );

        SalesReturn existing = existingExchangeReturn();
        existing.setIdempotencyKey("EXCHANGE-KEY-1");
        existing.setRequestHash(hash);

        when(returnRepository.findByIdempotencyKey("EXCHANGE-KEY-1"))
                .thenReturn(Optional.of(existing));

        SalesReturnResponse response =
                returnService.createReturn(request, "EXCHANGE-KEY-1");

        assertEquals("RET-EXISTING", response.returnNumber());
        verify(salesRepository, never()).findByIdForUpdate(any());
        verify(salesRepository, never()).save(any());
        verifyNoInteractions(returnInventoryService);
    }

    @Test
    void changedRequestWithSameKeyReturnsConflict() {
        SalesReturnRequest request = exchangeRequest();
        SalesReturn existing = existingExchangeReturn();
        existing.setIdempotencyKey("EXCHANGE-KEY-1");
        existing.setRequestHash("different-hash");

        when(returnRepository.findByIdempotencyKey("EXCHANGE-KEY-1"))
                .thenReturn(Optional.of(existing));

        assertThrows(
                IdempotencyConflictException.class,
                () -> returnService.createReturn(
                        request,
                        "EXCHANGE-KEY-1"
                )
        );

        verify(salesRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void idempotencyUniqueViolationRollsBackAndReturnsConflictException() {
        SalesReturnRequest request = exchangeRequest();
        Sale original = sale(
                "SALE-ORIGINAL",
                "500.00",
                1L
        );
        SaleItem originalItem = new SaleItem(
                original,
                101L,
                2,
                money("250.00"),
                money("180.00"),
                money("500.00")
        );
        originalItem.setId(11L);
        original.addItem(originalItem);

        Sale replacement = sale(
                "SALE-REPLACEMENT",
                "500.00",
                2L
        );

        User processor = mock(User.class);
        when(actorResolver.requireReturnUser()).thenReturn(processor);

        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(original));
        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L,
                SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(0L);
        when(originalCreditCalculator.calculate(any(SalesReturn.class)))
                .thenReturn(money("500.00"));
        when(salesService.createExchangeReplacementSale(
                eq(null),
                any(),
                eq(money("500.00")),
                any(),
                any(),
                any(),
                eq(processor)
        )).thenReturn(replacement);

        SalesReturn conflictingReturn = existingExchangeReturn();
        conflictingReturn.setIdempotencyKey("EXCHANGE-KEY-1");
        conflictingReturn.setRequestHash("different-hash");
        when(returnRepository.findByIdempotencyKey("EXCHANGE-KEY-1"))
                .thenReturn(Optional.empty(), Optional.of(conflictingReturn));

        when(transactionManager.getTransaction(
                any(TransactionDefinition.class)
        )).thenReturn(new SimpleTransactionStatus());

        SQLException sqlException =
                new SQLException("duplicate key value", "23505");
        ConstraintViolationException constraintViolation =
                new ConstraintViolationException(
                        "duplicate key value",
                        sqlException,
                        "uq_sales_returns_idempotency_key"
                );
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "database constraint violation",
                        constraintViolation
                );
        when(returnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenThrow(violation);

        assertThrows(
                IdempotencyConflictException.class,
                () -> exchangeReturnOrchestrator.createExchange(
                        request,
                        "EXCHANGE-KEY-1"
                )
        );

        InOrder order = inOrder(returnRepository, transactionManager);
        order.verify(returnRepository)
                .findByIdempotencyKey("EXCHANGE-KEY-1");
        order.verify(transactionManager)
                .rollback(any(TransactionStatus.class));
        order.verify(returnRepository)
                .findByIdempotencyKey("EXCHANGE-KEY-1");
        verify(returnRepository, times(2))
                .findByIdempotencyKey("EXCHANGE-KEY-1");
        verify(transactionManager, never())
                .commit(any(TransactionStatus.class));
    }

    @Test
    void unrelatedUniqueConstraintViolationIsNotReclassified() {
        SalesReturnRequest request = exchangeRequest();
        Sale original = sale("SALE-ORIGINAL", "500.00", 1L);
        SaleItem originalItem = new SaleItem(
                original,
                101L,
                1,
                money("500.00"),
                money("300.00"),
                money("500.00")
        );
        originalItem.setId(11L);
        original.addItem(originalItem);

        Sale replacement = sale("SALE-REPLACEMENT", "500.00", 2L);

        User processor = mock(User.class);
        when(actorResolver.requireReturnUser()).thenReturn(processor);
        when(returnRepository.findByIdempotencyKey("EXCHANGE-KEY-1"))
                .thenReturn(Optional.empty());
        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(original));
        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L,
                SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(0L);
        when(originalCreditCalculator.calculate(any(SalesReturn.class)))
                .thenReturn(money("500.00"));
        when(salesService.createExchangeReplacementSale(
                eq(null),
                any(),
                eq(money("500.00")),
                any(),
                any(),
                any(),
                eq(processor)
        )).thenReturn(replacement);
        when(transactionManager.getTransaction(
                any(TransactionDefinition.class)
        )).thenReturn(new SimpleTransactionStatus());

        SQLException sqlException =
                new SQLException("duplicate key value", "23505");
        ConstraintViolationException constraintViolation =
                new ConstraintViolationException(
                        "duplicate key value",
                        sqlException,
                        "uq_sales_returns_unrelated_unique"
                );
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "database constraint violation",
                        constraintViolation
                );
        when(returnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenThrow(violation);

        DataIntegrityViolationException thrown = assertThrows(
                DataIntegrityViolationException.class,
                () -> exchangeReturnOrchestrator.createExchange(
                        request,
                        "EXCHANGE-KEY-1"
                )
        );

        assertSame(violation, thrown);
        InOrder order = inOrder(returnRepository, transactionManager);
        order.verify(returnRepository)
                .findByIdempotencyKey("EXCHANGE-KEY-1");
        order.verify(transactionManager)
                .rollback(any(TransactionStatus.class));
        verify(returnRepository, times(1))
                .findByIdempotencyKey("EXCHANGE-KEY-1");
        verify(transactionManager, never())
                .commit(any(TransactionStatus.class));
    }

    @Test
    void failureAfterSettlementAndReplacementSaleRollsBackExchangeTransaction() {
        SalesReturnRequest request = exchangeRequest();
        Sale original = sale("SALE-ORIGINAL", "500.00", 1L);
        SaleItem originalItem = new SaleItem(
                original,
                101L,
                2,
                money("250.00"),
                money("180.00"),
                money("500.00")
        );
        originalItem.setId(11L);
        original.addItem(originalItem);
        Sale replacement = sale("SALE-REPLACEMENT", "500.00", 2L);
        replacement.setExchangeReplacement(true);

        User processor = mock(User.class);
        when(actorResolver.requireReturnUser()).thenReturn(processor);
        when(returnRepository.findByIdempotencyKey("EXCHANGE-KEY-1"))
                .thenReturn(Optional.empty());
        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(original));
        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L,
                SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(0L);
        when(originalCreditCalculator.calculate(any(SalesReturn.class)))
                .thenReturn(money("500.00"));
        when(salesService.createExchangeReplacementSale(
                eq(null),
                any(),
                eq(money("500.00")),
                any(),
                any(),
                any(),
                eq(processor)
        )).thenReturn(replacement);
        when(returnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenAnswer(invocation -> {
                    SalesReturn salesReturn = invocation.getArgument(0);
                    salesReturn.setReturnNumber("RET-ROLLBACK");
                    return salesReturn;
                });
        when(transactionManager.getTransaction(
                any(TransactionDefinition.class)
        )).thenReturn(new SimpleTransactionStatus());
        doThrow(new IllegalStateException("Return stock restoration failed"))
                .when(returnInventoryService)
                .restoreReturnedStock(any(SalesReturn.class));

        assertThrows(
                IllegalStateException.class,
                () -> exchangeReturnOrchestrator.createExchange(
                        request,
                        "EXCHANGE-KEY-1"
                )
        );

        verify(salesService).createExchangeReplacementSale(
                eq(null),
                any(),
                eq(money("500.00")),
                any(),
                any(),
                any(),
                eq(processor)
        );
        verify(settlementRepository).saveAndFlush(any(SalesReturnSettlement.class));
        verify(returnInventoryService).restoreReturnedStock(any(SalesReturn.class));
        verify(transactionManager).rollback(any(TransactionStatus.class));
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
        verify(returnRepository).findByIdempotencyKey("EXCHANGE-KEY-1");
    }

    private SalesReturnRequest exchangeRequest() {
        return new SalesReturnRequest(
                1L,
                SalesReturn.ReturnType.EXCHANGE,
                "Wrong part",
                null,
                null,
                List.of(
                        new SalesReturnRequest.ReturnItemRequest(
                                11L,
                                1
                        )
                ),
                new ExchangeReplacementRequest(
                        List.of(
                                new ExchangeReplacementItemRequest(
                                        101L,
                                        1
                                )
                        ),
                        null,
                        null,
                        null,
                        null
                )
        );
    }

    private SalesReturn existingExchangeReturn() {
        Sale original = sale("SALE-ORIGINAL", "500.00", 1L);
        Sale replacement = sale("SALE-REPLACEMENT", "500.00", 2L);

        SalesReturn salesReturn = new SalesReturn();
        salesReturn.setReturnNumber("RET-EXISTING");
        salesReturn.setSale(original);
        salesReturn.setExchangeSale(replacement);
        salesReturn.setReturnType(SalesReturn.ReturnType.EXCHANGE);
        salesReturn.setStatus(SalesReturn.ReturnStatus.ACCEPTED);
        salesReturn.setRefundAmount(BigDecimal.ZERO);

        User processor = mock(User.class);
        salesReturn.setProcessedBy(processor);
        return salesReturn;
    }

    private Sale sale(String number, String total, Long id) {
        Sale sale = new Sale(
                number,
                null,
                Instant.parse("2026-11-27T09:49:00Z"),
                SaleStatus.COMPLETED,
                money(total),
                BigDecimal.ZERO,
                money(total),
                PaymentMethod.CASH,
                null
        );
        sale.setId(id);
        return sale;
    }

    private BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
