package com.bajaj.inventory_backend.reports;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PurchaseReportResponse(
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalPurchases,
        BigDecimal totalDiscounts,
        long totalTransactions
) {}