package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.sales.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReturnServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-11-27T09:49:00Z");

    private SalesReturnRepository returnRepository;
    private SalesReturnItemRepository returnItemRepository;
    private SalesRepository salesRepository;
    private ReturnActorResolver actorResolver;
    private ReturnInventoryService returnInventoryService;
    private ReturnService service;
    private TestTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        returnRepository = mock(SalesReturnRepository.class);
        returnItemRepository = mock(SalesReturnItemRepository.class);
        salesRepository = mock(SalesRepository.class);
        actorResolver = mock(ReturnActorResolver.class);
        returnInventoryService = mock(ReturnInventoryService.class);

        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        ReturnService target = new ReturnService(
                returnRepository,
                returnItemRepository,
                salesRepository,
                actorResolver,
                returnInventoryService,
                clock
        );

        transactionManager = new TestTransactionManager();
        ProxyFactory proxyFactory = new ProxyFactory(target);
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAdvice(new TransactionInterceptor(
                transactionManager,
                new AnnotationTransactionAttributeSource()
        ));
        service = (ReturnService) proxyFactory.getProxy();

        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertFalse(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            return null;
        }).when(returnInventoryService)
                .restoreReturnedStock(any(SalesReturn.class));
    }

    @Test
    void rejectsReturnOutsideSevenDayWindow() {
        Sale sale = createSale(NOW.minusSeconds(8L * 24 * 60 * 60));
        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sale));

        SalesReturnRequest request = refundRequest(11L, 1);

        assertThrows(RuntimeException.class,
                () -> service.createReturn(request));

        verifyNoInteractions(returnInventoryService);
        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsQuantityExceedingRemainingPurchasedQuantity() {
        Sale sale = createSale(NOW.minusSeconds(24 * 60 * 60));
        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sale));

        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L, SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(1L);

        SalesReturnRequest request = refundRequest(11L, 2);

        assertThrows(RuntimeException.class,
                () -> service.createReturn(request));

        verifyNoInteractions(returnInventoryService);
        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsMixedRefundAndExchangeReturnsExceedingSoldQuantity() {
        Sale sale = createSale(NOW.minusSeconds(24 * 60 * 60));
        Sale replacementSale = new Sale(
                "SALE-REPLACEMENT-MIXED",
                null,
                NOW,
                SaleStatus.COMPLETED,
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("100.00"),
                PaymentMethod.CASH,
                null
        );
        replacementSale.setId(2L);

        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sale));
        when(salesRepository.findById(2L))
                .thenReturn(Optional.of(replacementSale));

        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L, SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(1L);

        SalesReturnRequest request = new SalesReturnRequest(
                1L,
                SalesReturn.ReturnType.EXCHANGE,
                "Exchange after prior refund",
                null,
                2L,
                List.of(new SalesReturnRequest.ReturnItemRequest(11L, 2))
        );

        assertThrows(
                RuntimeException.class,
                () -> service.createReturn(request)
        );

        verifyNoInteractions(returnInventoryService);
        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void calculatesPartialRefundAfterAllocatingSaleDiscount() {
        Sale sale = createDiscountedSale();
        User processor = mock(User.class);

        when(processor.getId()).thenReturn(7L);
        when(processor.getFullName()).thenReturn("Test Cashier");

        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(sale));
        when(actorResolver.requireReturnUser()).thenReturn(processor);

        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L, SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(0L);

        when(returnItemRepository.sumQuantityBySaleItemIdAndStatusAndReturnType(
                11L,
                SalesReturn.ReturnStatus.ACCEPTED,
                SalesReturn.ReturnType.REFUND
        )).thenReturn(0L, 0L);

        when(returnItemRepository.sumRefundAmountBySaleItemIdAndStatusAndReturnType(
                11L,
                SalesReturn.ReturnStatus.ACCEPTED,
                SalesReturn.ReturnType.REFUND
        )).thenReturn(BigDecimal.ZERO);

        when(returnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createReturn(refundRequest(11L, 1));

        assertEquals("REFUND", response.returnType());
        assertEquals("ACCEPTED", response.status());
        assertEquals(0, new BigDecimal("45.00").compareTo(response.refundAmount()));
        assertEquals(0, new BigDecimal("45.00").compareTo(
                response.items().get(0).lineRefundAmount()
        ));
        assertEquals(SaleStatus.PARTIALLY_REFUNDED, sale.getStatus());

        verify(returnInventoryService).restoreReturnedStock(any(SalesReturn.class));
        assertEquals(1, transactionManager.getCommitCount());
        assertEquals(0, transactionManager.getRollbackCount());
    }

    @Test
    void processesExchangeWithoutChangingOriginalSaleStatus() {
        Sale originalSale = createSale(NOW.minusSeconds(24 * 60 * 60));
        Sale replacementSale = new Sale(
                "SALE-REPLACEMENT-002",
                null,
                NOW,
                SaleStatus.COMPLETED,
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("100.00"),
                PaymentMethod.CASH,
                null
        );
        replacementSale.setId(2L);

        User processor = mock(User.class);
        when(processor.getId()).thenReturn(7L);
        when(processor.getFullName()).thenReturn("Test Cashier");

        when(salesRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(originalSale));
        when(salesRepository.findById(2L))
                .thenReturn(Optional.of(replacementSale));
        when(actorResolver.requireReturnUser()).thenReturn(processor);
        when(returnItemRepository.sumQuantityBySaleItemIdAndStatus(
                11L, SalesReturn.ReturnStatus.ACCEPTED
        )).thenReturn(0L);
        when(returnRepository.saveAndFlush(any(SalesReturn.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnRequest request = new SalesReturnRequest(
                1L,
                SalesReturn.ReturnType.EXCHANGE,
                "Exchange for replacement",
                null,
                2L,
                List.of(new SalesReturnRequest.ReturnItemRequest(11L, 1))
        );

        SalesReturnResponse response = service.createReturn(request);

        assertEquals("EXCHANGE", response.returnType());
        assertEquals("ACCEPTED", response.status());
        assertEquals(0, BigDecimal.ZERO.compareTo(response.refundAmount()));
        assertEquals(2L, response.exchangeSaleId());
        assertEquals("SALE-REPLACEMENT-002", response.exchangeSaleNumber());
        assertEquals(SaleStatus.COMPLETED, originalSale.getStatus());
        assertNull(response.settlement());

        verify(returnInventoryService).restoreReturnedStock(any(SalesReturn.class));
        assertEquals(1, transactionManager.getCommitCount());
        assertEquals(0, transactionManager.getRollbackCount());
    }
    private Sale createSale(Instant saleDate) {
        Sale sale = new Sale(
                "SALE-TEST-001",
                null,
                saleDate,
                SaleStatus.COMPLETED,
                new BigDecimal("200.00"),
                BigDecimal.ZERO,
                new BigDecimal("200.00"),
                PaymentMethod.CASH,
                null
        );
        sale.setId(1L);

        SaleItem item = new SaleItem(
                sale,
                101L,
                2,
                new BigDecimal("100.00"),
                new BigDecimal("70.00"),
                new BigDecimal("200.00")
        );
        item.setId(11L);
        sale.addItem(item);

        return sale;
    }

    private Sale createDiscountedSale() {
        Sale sale = new Sale(
                "SALE-TEST-002",
                null,
                NOW.minusSeconds(24 * 60 * 60),
                SaleStatus.COMPLETED,
                new BigDecimal("200.00"),
                new BigDecimal("20.00"),
                new BigDecimal("180.00"),
                PaymentMethod.CASH,
                null
        );
        sale.setId(1L);

        SaleItem firstItem = new SaleItem(
                sale, 101L, 2,
                new BigDecimal("50.00"),
                new BigDecimal("30.00"),
                new BigDecimal("100.00")
        );
        firstItem.setId(11L);

        SaleItem secondItem = new SaleItem(
                sale, 102L, 2,
                new BigDecimal("50.00"),
                new BigDecimal("30.00"),
                new BigDecimal("100.00")
        );
        secondItem.setId(12L);

        sale.addItem(firstItem);
        sale.addItem(secondItem);

        return sale;
    }

    private SalesReturnRequest refundRequest(Long saleItemId, int quantity) {
        return new SalesReturnRequest(
                1L,
                SalesReturn.ReturnType.REFUND,
                "Test return",
                PaymentMethod.CASH,
                null,
                List.of(new SalesReturnRequest.ReturnItemRequest(
                        saleItemId, quantity
                ))
        );
    }

    private static final class TestTransactionManager
            extends AbstractPlatformTransactionManager {
        private int commitCount;
        private int rollbackCount;

        @Override
        protected Object doGetTransaction() {
            return new TestTransaction();
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return ((TestTransaction) transaction).active;
        }

        @Override
        protected void doBegin(
                Object transaction,
                TransactionDefinition definition
        ) {
            ((TestTransaction) transaction).active = true;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitCount++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbackCount++;
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            ((TestTransaction) transaction).active = false;
        }

        int getCommitCount() {
            return commitCount;
        }

        int getRollbackCount() {
            return rollbackCount;
        }
    }

    private static final class TestTransaction {
        private boolean active;
    }
}

