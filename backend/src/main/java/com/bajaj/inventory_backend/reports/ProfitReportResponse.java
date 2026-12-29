package com.bajaj.inventory_backend.reports;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProfitReportResponse(
        LocalDate fromDate,
        LocalDate toDate,
        BigDecimal totalRevenue,
        BigDecimal totalCost,
        BigDecimal grossProfit,
        long totalTransactions
) {}