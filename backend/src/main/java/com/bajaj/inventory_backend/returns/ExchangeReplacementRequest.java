package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record ExchangeReplacementRequest(

        @NotEmpty
        List<@Valid ExchangeReplacementItemRequest> replacementItems,

        PaymentMethod customerPaymentMethod,

        @Size(max = 100)
        String customerPaymentReference,

        @DecimalMin(value = "0.00", inclusive = true)
        @Digits(integer = 10, fraction = 2)
        BigDecimal amountTendered,

        PaymentMethod customerRefundMethod

) {}
