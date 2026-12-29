
package com.bajaj.inventory_backend.reports;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesPeriodReportResponse(
        LocalDate periodStart,
        BigDecimal totalSales,
        BigDecimal totalDiscounts,
        long totalTransactions
) {
}
