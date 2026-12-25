package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExchangeAccountingCalculatorTest {

    @Test
    void calculatesPositiveDifference() {
        ExchangeAccountingCalculator.Settlement settlement =
                ExchangeAccountingCalculator.calculate(
                        money("500.00"),
                        money("900.00")
                );

        assertMoney("500.00", settlement.originalSaleCredit());
        assertMoney("900.00", settlement.replacementSaleTotal());
        assertMoney("500.00", settlement.exchangeCreditApplied());
        assertMoney("400.00", settlement.customerAmountPaid());
        assertMoney("0.00", settlement.customerRefundAmount());
    }

    @Test
    void calculatesNegativeDifference() {
        ExchangeAccountingCalculator.Settlement settlement =
                ExchangeAccountingCalculator.calculate(
                        money("500.00"),
                        money("300.00")
                );

        assertMoney("500.00", settlement.originalSaleCredit());
        assertMoney("300.00", settlement.replacementSaleTotal());
        assertMoney("300.00", settlement.exchangeCreditApplied());
        assertMoney("0.00", settlement.customerAmountPaid());
        assertMoney("200.00", settlement.customerRefundAmount());
    }

    @Test
    void calculatesEqualValueExchange() {
        ExchangeAccountingCalculator.Settlement settlement =
                ExchangeAccountingCalculator.calculate(
                        money("500.00"),
                        money("500.00")
                );

        assertMoney("500.00", settlement.originalSaleCredit());
        assertMoney("500.00", settlement.replacementSaleTotal());
        assertMoney("500.00", settlement.exchangeCreditApplied());
        assertMoney("0.00", settlement.customerAmountPaid());
        assertMoney("0.00", settlement.customerRefundAmount());
    }

    @Test
    void rejectsNegativeOriginalSaleCredit() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ExchangeAccountingCalculator.calculate(
                        money("-1.00"),
                        money("300.00")
                )
        );
    }

    @Test
    void rejectsNegativeReplacementSaleTotal() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ExchangeAccountingCalculator.calculate(
                        money("500.00"),
                        money("-1.00")
                )
        );
    }

    @Test
    void rejectsSettlementAmountWithMoreThanTwoDecimalPlaces() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ExchangeAccountingCalculator.Settlement(
                        money("500.00"),
                        money("900.00"),
                        money("500.00"),
                        money("100.005"),
                        money("0.00")
                )
        );
    }

    @Test
    void rejectsNegativeAmountsInAManuallyConstructedSettlement() {
        ExchangeAccountingCalculator.Settlement settlement =
                new ExchangeAccountingCalculator.Settlement(
                        money("500.00"),
                        money("300.00"),
                        money("300.00"),
                        money("-1.00"),
                        money("200.00")
                );

        assertThrows(
                IllegalArgumentException.class,
                settlement::validate
        );
    }

    @Test
    void rejectsInconsistentReplacementSaleTotal() {
        ExchangeAccountingCalculator.Settlement settlement =
                new ExchangeAccountingCalculator.Settlement(
                        money("500.00"),
                        money("900.00"),
                        money("500.00"),
                        money("300.00"),
                        money("0.00")
                );

        assertThrows(
                IllegalArgumentException.class,
                settlement::validate
        );
    }

    @Test
    void rejectsInconsistentOriginalSaleCredit() {
        ExchangeAccountingCalculator.Settlement settlement =
                new ExchangeAccountingCalculator.Settlement(
                        money("500.00"),
                        money("300.00"),
                        money("300.00"),
                        money("0.00"),
                        money("100.00")
                );

        assertThrows(
                IllegalArgumentException.class,
                settlement::validate
        );
    }

    @Test
    void keepsPureMonetaryRefundAccountingSeparate() {
        SalesReturn pureRefund = new SalesReturn();
        pureRefund.setRefundAmount(money("200.00"));
        pureRefund.setRefundMethod(PaymentMethod.CASH);

        ExchangeAccountingCalculator.Settlement exchange =
                ExchangeAccountingCalculator.calculate(
                        money("500.00"),
                        money("300.00")
                );

        assertMoney("200.00", pureRefund.getRefundAmount());
        assertEquals(PaymentMethod.CASH, pureRefund.getRefundMethod());
        assertMoney("200.00", exchange.customerRefundAmount());
        assertMoney("300.00", exchange.replacementSaleTotal());
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual));
    }
}
