package com.bajaj.inventory_backend.returns;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public final class ExchangeAccountingCalculator {

    private ExchangeAccountingCalculator() {
    }

    public static Settlement calculate(
            BigDecimal originalSaleCredit,
            BigDecimal replacementSaleTotal
    ) {
        BigDecimal credit = money(originalSaleCredit, "originalSaleCredit");
        BigDecimal replacement = money(replacementSaleTotal, "replacementSaleTotal");

        BigDecimal exchangeCreditApplied;
        BigDecimal customerAmountPaid;
        BigDecimal customerRefundAmount;

        int comparison = replacement.compareTo(credit);

        if (comparison <= 0) {
            exchangeCreditApplied = replacement;
            customerAmountPaid = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
            customerRefundAmount = credit.subtract(replacement);
        } else {
            exchangeCreditApplied = credit;
            customerAmountPaid = replacement.subtract(credit);
            customerRefundAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }

        exchangeCreditApplied = scaled(exchangeCreditApplied);
        customerAmountPaid = scaled(customerAmountPaid);
        customerRefundAmount = scaled(customerRefundAmount);

        Settlement settlement = new Settlement(
                credit,
                replacement,
                exchangeCreditApplied,
                customerAmountPaid,
                customerRefundAmount
        );
        settlement.validate();
        return settlement;
    }

    private static BigDecimal money(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        validateScale(value, name);
        if (value.signum() < 0) {
            throw new IllegalArgumentException(name + " cannot be negative");
        }
        return scaled(value);
    }

    private static BigDecimal scaled(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static void validateScale(BigDecimal value, String name) {
        if (value.scale() > 2) {
            throw new IllegalArgumentException(name + " must have no more than two decimal places");
        }
    }

    public record Settlement(
            BigDecimal originalSaleCredit,
            BigDecimal replacementSaleTotal,
            BigDecimal exchangeCreditApplied,
            BigDecimal customerAmountPaid,
            BigDecimal customerRefundAmount
    ) {
        public Settlement {
            originalSaleCredit = Objects.requireNonNull(originalSaleCredit, "originalSaleCredit");
            replacementSaleTotal = Objects.requireNonNull(replacementSaleTotal, "replacementSaleTotal");
            exchangeCreditApplied = Objects.requireNonNull(exchangeCreditApplied, "exchangeCreditApplied");
            customerAmountPaid = Objects.requireNonNull(customerAmountPaid, "customerAmountPaid");
            customerRefundAmount = Objects.requireNonNull(customerRefundAmount, "customerRefundAmount");

            validateScale(originalSaleCredit, "originalSaleCredit");
            validateScale(replacementSaleTotal, "replacementSaleTotal");
            validateScale(exchangeCreditApplied, "exchangeCreditApplied");
            validateScale(customerAmountPaid, "customerAmountPaid");
            validateScale(customerRefundAmount, "customerRefundAmount");

            originalSaleCredit = originalSaleCredit.setScale(2, RoundingMode.HALF_UP);
            replacementSaleTotal = replacementSaleTotal.setScale(2, RoundingMode.HALF_UP);
            exchangeCreditApplied = exchangeCreditApplied.setScale(2, RoundingMode.HALF_UP);
            customerAmountPaid = customerAmountPaid.setScale(2, RoundingMode.HALF_UP);
            customerRefundAmount = customerRefundAmount.setScale(2, RoundingMode.HALF_UP);
        }

        public void validate() {
            if (originalSaleCredit.signum() < 0
                    || replacementSaleTotal.signum() < 0
                    || exchangeCreditApplied.signum() < 0
                    || customerAmountPaid.signum() < 0
                    || customerRefundAmount.signum() < 0) {
                throw new IllegalArgumentException("Exchange settlement amounts cannot be negative");
            }

            BigDecimal replacementEquation =
                    exchangeCreditApplied.add(customerAmountPaid);
            if (replacementEquation.compareTo(replacementSaleTotal) != 0) {
                throw new IllegalArgumentException(
                        "Replacement sale total must equal exchange credit applied plus customer amount paid"
                );
            }

            BigDecimal originalEquation =
                    exchangeCreditApplied.add(customerRefundAmount);
            if (originalEquation.compareTo(originalSaleCredit) != 0) {
                throw new IllegalArgumentException(
                        "Original sale credit must equal exchange credit applied plus customer refund amount"
                );
            }
        }
    }
}
