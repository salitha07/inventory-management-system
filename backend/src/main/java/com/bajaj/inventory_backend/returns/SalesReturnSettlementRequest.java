package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SalesReturnSettlementRequest(

        PaymentMethod customerPaymentMethod,

        @Size(max = 100)
        String customerPaymentReference,

        @DecimalMin(value = "0.00", inclusive = true)
        @Digits(integer = 10, fraction = 2)
        BigDecimal amountTendered,

        PaymentMethod customerRefundMethod

) {}
