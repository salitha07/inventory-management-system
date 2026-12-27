package com.bajaj.inventory_backend.returns;

import java.math.BigDecimal;

public record SalesReturnSettlementResponse(
        Long id,
        BigDecimal originalSaleCredit,
        BigDecimal replacementSaleTotal,
        BigDecimal exchangeCreditApplied,
        BigDecimal customerAmountPaid,
        String customerPaymentMethod,
        String customerPaymentReference,
        BigDecimal amountTendered,
        BigDecimal changeDue,
        BigDecimal customerRefundAmount,
        String customerRefundMethod
) {}
