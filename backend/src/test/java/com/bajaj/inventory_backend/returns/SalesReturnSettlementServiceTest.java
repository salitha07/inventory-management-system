package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.common.exception.DuplicateResourceException;
import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.SalesRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalesReturnSettlementServiceTest {

    private SalesReturnRepository returnRepository;
    private SalesReturnSettlementRepository settlementRepository;
    private SalesRepository salesRepository;
    private ExchangeOriginalCreditCalculator originalCreditCalculator;
    private ReturnService returnService;
    private SalesReturnSettlementService service;

    @BeforeEach
    void setUp() {
        returnRepository = mock(SalesReturnRepository.class);
        settlementRepository = mock(SalesReturnSettlementRepository.class);
        salesRepository = mock(SalesRepository.class);
        originalCreditCalculator = new ExchangeOriginalCreditCalculator();

        SalesReturnItemRepository returnItemRepository =
                mock(SalesReturnItemRepository.class);
        ReturnActorResolver actorResolver =
                mock(ReturnActorResolver.class);
        ReturnInventoryService inventoryService =
                mock(ReturnInventoryService.class);

        returnService = new ReturnService(
                returnRepository,
                returnItemRepository,
                salesRepository,
                actorResolver,
                inventoryService,
                Clock.fixed(
                        Instant.parse("2026-11-27T09:49:00Z"),
                        ZoneOffset.UTC
                )
        );

        service = new SalesReturnSettlementService(
                returnRepository,
                settlementRepository,
                salesRepository,
                originalCreditCalculator,
                returnService
        );
    }

    @Test
    void createsPositiveDifferenceSettlement() {
        SalesReturn salesReturn = exchangeReturn(
                "500.00",
                "900.00"
        );

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> {
                    SalesReturnSettlement settlement =
                            invocation.getArgument(0);
                    return settlement;
                });

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        PaymentMethod.CASH,
                        null,
                        money("450.00"),
                        null
                )
        );

        assertNotNull(response.settlement());
        assertMoney("500.00",
                response.settlement().originalSaleCredit());
        assertMoney("900.00",
                response.settlement().replacementSaleTotal());
        assertMoney("500.00",
                response.settlement().exchangeCreditApplied());
        assertMoney("400.00",
                response.settlement().customerAmountPaid());
        assertMoney("50.00",
                response.settlement().changeDue());
        assertEquals("CASH",
                response.settlement().customerPaymentMethod());
        assertMoney("0.00",
                response.settlement().customerRefundAmount());
    }

    @Test
    void rejectsCashPaymentReferenceBeforeSavingSettlement() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));

        assertThrows(
                ResponseStatusException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                "CASH-REF-400",
                                money("450.00"),
                                null
                        )
                )
        );

        verify(settlementRepository, never())
                .save(any(SalesReturnSettlement.class));
        verify(settlementRepository, never())
                .saveAndFlush(any(SalesReturnSettlement.class));
    }

    @Test
    void normalizesWhitespaceCashPaymentReferenceBeforeValidation() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        PaymentMethod.CASH,
                        "   ",
                        money("450.00"),
                        null
                )
        );

        assertNull(response.settlement().customerPaymentReference());
    }

    @Test
    void createsNegativeDifferenceSettlement() {
        SalesReturn salesReturn = exchangeReturn(
                "500.00",
                "300.00"
        );

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        null,
                        null,
                        null,
                        PaymentMethod.CASH
                )
        );

        assertMoney("300.00",
                response.settlement().exchangeCreditApplied());
        assertMoney("0.00",
                response.settlement().customerAmountPaid());
        assertMoney("200.00",
                response.settlement().customerRefundAmount());
        assertEquals("CASH",
                response.settlement().customerRefundMethod());
    }

    @Test
    void createsEqualValueSettlementWithoutPaymentOrRefund() {
        SalesReturn salesReturn = exchangeReturn(
                "500.00",
                "500.00"
        );

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(null, null, null, null)
        );

        assertMoney("0.00",
                response.settlement().customerAmountPaid());
        assertMoney("0.00",
                response.settlement().customerRefundAmount());
        assertNull(response.settlement().customerPaymentMethod());
        assertNull(response.settlement().customerRefundMethod());
    }

    @Test
    void rejectsDuplicateSettlementForReturn() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(true);

        assertThrows(
                RuntimeException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("400.00"),
                                null
                        )
                )
        );

        verify(settlementRepository, never())
                .saveAndFlush(any(SalesReturnSettlement.class));
    }

    @Test
    void translatesExactSettlementUniqueConstraintViolation() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));

        SQLException sqlException =
                new SQLException("duplicate key value", "23505");
        ConstraintViolationException constraintViolation =
                new ConstraintViolationException(
                        "duplicate key value",
                        sqlException,
                        "uq_sales_return_settlements_sales_return"
                );
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "database constraint violation",
                        constraintViolation
                );
        when(settlementRepository.saveAndFlush(
                any(SalesReturnSettlement.class)
        )).thenThrow(violation);

        DuplicateResourceException conflict = assertThrows(
                DuplicateResourceException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("450.00"),
                                null
                        )
                )
        );

        assertEquals(
                "A settlement already exists for this return",
                conflict.getMessage()
        );
    }

    @Test
    void propagatesUnrelatedUniqueConstraintViolation() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));

        SQLException sqlException =
                new SQLException(
                        "duplicate key value for uq_sales_return_settlements_sales_return",
                        "23505"
                );
        ConstraintViolationException constraintViolation =
                new ConstraintViolationException(
                        "duplicate key value",
                        sqlException,
                        "uq_sales_return_settlements_other"
                );
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "database constraint violation",
                        constraintViolation
                );
        when(settlementRepository.saveAndFlush(
                any(SalesReturnSettlement.class)
        )).thenThrow(violation);

        DataIntegrityViolationException thrown = assertThrows(
                DataIntegrityViolationException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("450.00"),
                                null
                        )
                )
        );

        assertSame(violation, thrown);
    }

    @Test
    void rejectsReplacementSaleReusedByAnotherSettlement() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(true);

        assertThrows(
                RuntimeException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("400.00"),
                                null
                        )
                )
        );
    }

    @Test
    void rejectsPureRefundReturn() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");
        salesReturn.setReturnType(SalesReturn.ReturnType.REFUND);

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));

        assertThrows(
                RuntimeException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("400.00"),
                                null
                        )
                )
        );
    }

    @Test
    void rejectsWrongReplacementSale() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");
        Sale otherReplacement = sale("OTHER", "900.00", 3L);

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(otherReplacement));

        assertThrows(
                RuntimeException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("400.00"),
                                null
                        )
                )
        );
    }

    @Test
    void rejectsCashTenderBelowCustomerAmountPaid() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));

        assertThrows(
                ResponseStatusException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CASH,
                                null,
                                money("300.00"),
                                null
                        )
                )
        );
    }

    @Test
    void calculatesPartialQuantityCreditWithExistingHalfUpRounding() {
        Sale original = sale("SALE-PARTIAL", "100.00", 1L);
        original.setSubtotal(money("100.00"));
        original.setDiscount(money("1.00"));

        SaleItem originalItem = new SaleItem(
                original,
                101L,
                2,
                money("50.00"),
                money("30.00"),
                money("100.00")
        );
        originalItem.setId(11L);
        original.addItem(originalItem);

        SalesReturn salesReturn = new SalesReturn();
        salesReturn.setSale(original);
        salesReturn.setReturnType(SalesReturn.ReturnType.EXCHANGE);
        salesReturn.setStatus(SalesReturn.ReturnStatus.ACCEPTED);

        SalesReturnItem returnItem = new SalesReturnItem();
        returnItem.setSaleItem(originalItem);
        returnItem.setProductId(101L);
        returnItem.setQuantity(1);
        returnItem.setUnitRefundAmount(BigDecimal.ZERO);
        returnItem.setLineRefundAmount(BigDecimal.ZERO);
        salesReturn.addItem(returnItem);

        assertMoney(
                "49.50",
                originalCreditCalculator.calculate(salesReturn)
        );
    }

    @Test
    void trimsPaymentReferenceBeforeSaving() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        PaymentMethod.CARD,
                        "  CARD-REFERENCE-123  ",
                        null,
                        null
                )
        );

        assertEquals(
                "CARD-REFERENCE-123",
                response.settlement().customerPaymentReference()
        );
    }

    @Test
    void convertsBlankPaymentReferenceToNull() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        PaymentMethod.CARD,
                        "   ",
                        null,
                        null
                )
        );

        assertNull(response.settlement().customerPaymentReference());
    }

    @Test
    void rejectsPaymentReferenceLongerThan100Characters() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));

        assertThrows(
                ResponseStatusException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CARD,
                                "R".repeat(101),
                                null,
                                null
                        )
                )
        );

        verify(settlementRepository, never())
                .saveAndFlush(any(SalesReturnSettlement.class));
    }

    @Test
    void assignsBothSidesOfSettlementRelationshipAfterSuccessfulSave() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");
        AtomicReference<SalesReturnSettlement> savedSettlement =
                new AtomicReference<>();

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenAnswer(invocation -> {
                    SalesReturnSettlement settlement =
                            invocation.getArgument(0);
                    settlement.setSalesReturn(salesReturn);
                    savedSettlement.set(settlement);
                    return settlement;
                });

        SalesReturnResponse response = service.createSettlement(
                1L,
                new SalesReturnSettlementRequest(
                        PaymentMethod.CARD,
                        "CARD-123",
                        null,
                        null
                )
        );

        assertNotNull(response.settlement());
        assertSame(savedSettlement.get(), salesReturn.getSettlement());
        assertSame(salesReturn, savedSettlement.get().getSalesReturn());
    }

    @Test
    void preservesInverseRelationshipWhenSaveFails() {
        SalesReturn salesReturn = exchangeReturn("500.00", "900.00");
        assertNull(salesReturn.getSettlement());

        when(returnRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(salesReturn));
        when(settlementRepository.existsBySalesReturn_Id(1L))
                .thenReturn(false);
        when(settlementRepository.existsByReplacementSale_Id(2L))
                .thenReturn(false);
        when(salesRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(salesReturn.getExchangeSale()));
        when(settlementRepository.saveAndFlush(any(SalesReturnSettlement.class)))
                .thenThrow(new RuntimeException("Simulated settlement save failure"));

        assertThrows(
                RuntimeException.class,
                () -> service.createSettlement(
                        1L,
                        new SalesReturnSettlementRequest(
                                PaymentMethod.CARD,
                                "CARD-123",
                                null,
                                null
                        )
                )
        );

        assertNull(salesReturn.getSettlement());
    }

    private SalesReturn exchangeReturn(
            String originalCreditText,
            String replacementTotalText
    ) {
        Sale original = sale(
                "SALE-ORIGINAL",
                "500.00",
                1L
        );
        original.setStatus(SaleStatus.COMPLETED);

        SaleItem originalItem = new SaleItem(
                original,
                101L,
                2,
                money("250.00"),
                money("180.00"),
                money(originalCreditText)
        );
        originalItem.setId(11L);
        original.addItem(originalItem);

        Sale replacement =
                sale("SALE-REPLACEMENT", replacementTotalText, 2L);

        SalesReturn salesReturn = new SalesReturn();
        salesReturn.setReturnNumber("RET-TEST");
        salesReturn.setSale(original);
        salesReturn.setExchangeSale(replacement);
        salesReturn.setReturnType(SalesReturn.ReturnType.EXCHANGE);
        salesReturn.setStatus(SalesReturn.ReturnStatus.ACCEPTED);

        com.bajaj.inventory_backend.entity.User processor =
                mock(com.bajaj.inventory_backend.entity.User.class);
        when(processor.getId()).thenReturn(7L);
        when(processor.getFullName()).thenReturn("Test Cashier");
        salesReturn.setProcessedBy(processor);

        SalesReturnItem returnItem = new SalesReturnItem();
        returnItem.setSaleItem(originalItem);
        returnItem.setProductId(101L);
        returnItem.setQuantity(2);
        returnItem.setUnitRefundAmount(BigDecimal.ZERO);
        returnItem.setLineRefundAmount(BigDecimal.ZERO);
        salesReturn.addItem(returnItem);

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

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual));
    }
}
