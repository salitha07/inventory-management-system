package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SalesReturnSettlementTest {

    @Test
    void acceptsPositiveDifferenceSettlement() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CASH);
        settlement.setAmountTendered(money("450.00"));
        settlement.setChangeDue(money("50.00"));

        settlement.validate();

        assertMoney("900.00", settlement.getReplacementSaleTotal());
        assertMoney("400.00", settlement.getCustomerAmountPaid());
    }

    @Test
    void acceptsNegativeDifferenceSettlement() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "300.00",
                "300.00",
                "0.00",
                "200.00"
        );
        settlement.setCustomerRefundMethod(PaymentMethod.CASH);

        settlement.validate();

        assertMoney("300.00", settlement.getExchangeCreditApplied());
        assertMoney("200.00", settlement.getCustomerRefundAmount());
    }

    @Test
    void acceptsEqualValueSettlement() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "500.00",
                "500.00",
                "0.00",
                "0.00"
        );

        settlement.validate();

        assertMoney("500.00", settlement.getOriginalSaleCredit());
        assertMoney("500.00", settlement.getReplacementSaleTotal());
        assertMoney("0.00", settlement.getCustomerAmountPaid());
        assertMoney("0.00", settlement.getCustomerRefundAmount());
    }

    @Test
    void rejectsMoreThanTwoDecimalPlaces() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerAmountPaid(money("400.005"));
        settlement.setCustomerPaymentMethod(PaymentMethod.CASH);
        settlement.setAmountTendered(money("450.00"));
        settlement.setChangeDue(money("49.995"));

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void rejectsNegativeAmounts() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerRefundAmount(money("-1.00"));

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void rejectsInconsistentReplacementEquation() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "300.00",
                "0.00"
        );

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void rejectsInconsistentOriginalCreditEquation() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "300.00",
                "300.00",
                "0.00",
                "100.00"
        );

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void validatesCashTenderAndChangeAgainstCustomerPayment() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CASH);
        settlement.setAmountTendered(money("450.00"));
        settlement.setChangeDue(money("49.00"));

        assertThrows(IllegalArgumentException.class, settlement::validate);

        settlement.setChangeDue(money("50.00"));
        settlement.validate();
    }

    @Test
    void rejectsMissingCashTenderOrChange() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CASH);

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void rejectsCashAmountTenderedBelowCustomerPayment() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CASH);
        settlement.setAmountTendered(money("300.00"));
        settlement.setChangeDue(money("0.00"));

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void validatesNonCashPaymentWithoutTenderDetails() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CARD);
        settlement.setCustomerPaymentReference("CARD-REFERENCE-123");

        settlement.validate();

        assertEquals(PaymentMethod.CARD, settlement.getCustomerPaymentMethod());
        assertEquals("CARD-REFERENCE-123", settlement.getCustomerPaymentReference());
    }

    @Test
    void rejectsTenderDetailsForNonCashPayment() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "900.00",
                "500.00",
                "400.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CARD);
        settlement.setAmountTendered(money("400.00"));

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    @Test
    void rejectsPaymentDetailsForZeroCustomerPayment() {
        SalesReturnSettlement settlement = settlement(
                "500.00",
                "500.00",
                "500.00",
                "0.00",
                "0.00"
        );
        settlement.setCustomerPaymentMethod(PaymentMethod.CARD);

        assertThrows(IllegalArgumentException.class, settlement::validate);
    }

    private static SalesReturnSettlement settlement(
            String originalCredit,
            String replacementTotal,
            String exchangeCredit,
            String customerPaid,
            String customerRefund
    ) {
        SalesReturnSettlement settlement = new SalesReturnSettlement();
        settlement.setOriginalSaleCredit(money(originalCredit));
        settlement.setReplacementSaleTotal(money(replacementTotal));
        settlement.setExchangeCreditApplied(money(exchangeCredit));
        settlement.setCustomerAmountPaid(money(customerPaid));
        settlement.setCustomerRefundAmount(money(customerRefund));
        return settlement;
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, money(expected).compareTo(actual));
    }
}
