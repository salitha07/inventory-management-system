package com.bajaj.inventory_backend.returns;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SalesReturnResponse(

        Long id,
        String returnNumber,
        Long saleId,
        String originalSaleNumber,
        String returnType,
        String status,
        String reason,
        BigDecimal refundAmount,
        String refundMethod,
        Long exchangeSaleId,
        String exchangeSaleNumber,
        Long processedById,
        String processedByName,
        Instant returnDate,
        List<ReturnItemResponse> items,
        SettlementResponse settlement

) {

    public record ReturnItemResponse(

            Long id,
            Long saleItemId,
            Long productId,
            Integer quantity,
            BigDecimal unitRefundAmount,
            BigDecimal lineRefundAmount

    ) {}

    public SettlementResponse settlementOrNull() {
        return settlement;
    }

    public record SettlementResponse(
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

    public SalesReturnResponse(
            Long id,
            String returnNumber,
            Long saleId,
            String originalSaleNumber,
            String returnType,
            String status,
            String reason,
            BigDecimal refundAmount,
            String refundMethod,
            Long exchangeSaleId,
            String exchangeSaleNumber,
            Long processedById,
            String processedByName,
            Instant returnDate,
            List<ReturnItemResponse> items
    ) {
        this(
                id,
                returnNumber,
                saleId,
                originalSaleNumber,
                returnType,
                status,
                reason,
                refundAmount,
                refundMethod,
                exchangeSaleId,
                exchangeSaleNumber,
                processedById,
                processedByName,
                returnDate,
                items,
                null
        );
    }
}