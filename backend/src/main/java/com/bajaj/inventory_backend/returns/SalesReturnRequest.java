package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SalesReturnRequest(

        @NotNull
        Long saleId,

        @NotNull
        SalesReturn.ReturnType returnType,

        @Size(max = 500)
        String reason,

        PaymentMethod refundMethod,

        @Positive
        Long exchangeSaleId,

        @NotEmpty
            List<@Valid ReturnItemRequest> items,

            @Valid
            ExchangeReplacementRequest exchange

) {

    public record ReturnItemRequest(

            @NotNull
            @Positive
            Long saleItemId,

            @NotNull
            @Positive
            Integer quantity

    ) {}

    public SalesReturnRequest(
            Long saleId,
            SalesReturn.ReturnType returnType,
            String reason,
            PaymentMethod refundMethod,
            Long exchangeSaleId,
            List<ReturnItemRequest> items
    ) {
        this(
                saleId,
                returnType,
                reason,
                refundMethod,
                exchangeSaleId,
                items,
                null
        );
    }
}