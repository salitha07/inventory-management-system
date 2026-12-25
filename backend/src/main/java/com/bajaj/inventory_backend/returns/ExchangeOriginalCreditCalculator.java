package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public final class ExchangeOriginalCreditCalculator {

    public BigDecimal calculate(SalesReturn salesReturn) {
        if (salesReturn == null
                || salesReturn.getSale() == null
                || salesReturn.getItems() == null
                || salesReturn.getItems().isEmpty()) {
            throw new IllegalArgumentException(
                    "An accepted exchange return with return items is required");
        }

        Sale sale = salesReturn.getSale();
        Map<Long, BigDecimal> discountedLineTotals =
                calculateDiscountedLineTotals(sale);

        BigDecimal originalSaleCredit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (SalesReturnItem returnItem : salesReturn.getItems()) {
            if (returnItem.getSaleItem() == null
                    || returnItem.getQuantity() == null
                    || returnItem.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Exchange return contains an invalid sale item or quantity");
            }

            SaleItem saleItem = returnItem.getSaleItem();
            if (saleItem.getQuantity() == null
                    || saleItem.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Original sale item has an invalid sold quantity");
            }

            BigDecimal discountedLineTotal =
                    discountedLineTotals.get(saleItem.getId());
            if (discountedLineTotal == null) {
                throw new IllegalArgumentException(
                        "Unable to calculate discounted value for sale item "
                                + saleItem.getId());
            }

            BigDecimal lineCredit = discountedLineTotal
                    .multiply(BigDecimal.valueOf(returnItem.getQuantity()))
                    .divide(
                            BigDecimal.valueOf(saleItem.getQuantity()),
                            2,
                            RoundingMode.HALF_UP
                    );

            originalSaleCredit = originalSaleCredit
                    .add(lineCredit)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        if (originalSaleCredit.signum() < 0) {
            throw new IllegalArgumentException(
                    "Original sale credit cannot be negative");
        }
        if (originalSaleCredit.scale() > 2) {
            throw new IllegalArgumentException(
                    "Original sale credit must have no more than two decimal places");
        }

        return originalSaleCredit;
    }

    private Map<Long, BigDecimal> calculateDiscountedLineTotals(Sale sale) {
        List<SaleItem> saleItems = sale.getItems();

        BigInteger subtotalCents = sale.getSubtotal()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .toBigIntegerExact();

        BigInteger discountCents = sale.getDiscount()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .toBigIntegerExact();

        if (discountCents.signum() < 0
                || discountCents.compareTo(subtotalCents) > 0) {
            throw new IllegalArgumentException(
                    "Sale discount is outside the valid range");
        }

        Map<Long, BigInteger> discountAllocations = new HashMap<>();
        Map<Long, BigInteger> remainders = new HashMap<>();
        Map<Long, BigInteger> grossAmounts = new HashMap<>();
        BigInteger allocatedCents = BigInteger.ZERO;

        for (SaleItem item : saleItems) {
            BigInteger grossCents = item.getLineTotal()
                    .setScale(2, RoundingMode.HALF_UP)
                    .movePointRight(2)
                    .toBigIntegerExact();

            grossAmounts.put(item.getId(), grossCents);

            if (subtotalCents.signum() == 0) {
                discountAllocations.put(item.getId(), BigInteger.ZERO);
                remainders.put(item.getId(), BigInteger.ZERO);
                continue;
            }

            BigInteger[] allocation = discountCents
                    .multiply(grossCents)
                    .divideAndRemainder(subtotalCents);

            discountAllocations.put(item.getId(), allocation[0]);
            remainders.put(item.getId(), allocation[1]);
            allocatedCents = allocatedCents.add(allocation[0]);
        }

        BigInteger remainingCents =
                discountCents.subtract(allocatedCents);

        List<SaleItem> allocationOrder =
                new ArrayList<>(saleItems);
        allocationOrder.sort((left, right) -> {
            int remainderComparison =
                    remainders.get(right.getId())
                            .compareTo(remainders.get(left.getId()));

            return remainderComparison != 0
                    ? remainderComparison
                    : left.getId().compareTo(right.getId());
        });

        int centsToDistribute = remainingCents.intValueExact();
        if (centsToDistribute > allocationOrder.size()) {
            throw new IllegalArgumentException(
                    "Unable to allocate sale discount precisely");
        }

        for (int i = 0; i < centsToDistribute; i++) {
            Long itemId = allocationOrder.get(i).getId();
            discountAllocations.put(
                    itemId,
                    discountAllocations.get(itemId).add(BigInteger.ONE)
            );
        }

        Map<Long, BigDecimal> discountedTotals = new HashMap<>();
        for (SaleItem item : saleItems) {
            BigInteger netCents =
                    grossAmounts.get(item.getId())
                            .subtract(discountAllocations.get(item.getId()));

            discountedTotals.put(
                    item.getId(),
                    new BigDecimal(netCents, 2)
            );
        }

        return discountedTotals;
    }
}
