package com.bajaj.inventory_backend.returns;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ExchangeReplacementItemRequest(

        @NotNull
        @Positive
        Long productId,

        @NotNull
        @Positive
        Integer quantity

) {}
