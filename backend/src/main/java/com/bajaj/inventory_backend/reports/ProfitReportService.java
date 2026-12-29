package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.sales.SaleStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.math.BigDecimal;

@Service
@Transactional(readOnly = true)
public class ProfitReportService {

    private static final ZoneId SRI_LANKA_ZONE =
            ZoneId.of("Asia/Colombo");

    private final ProfitReportRepository profitReportRepository;

    public ProfitReportService(ProfitReportRepository profitReportRepository) {
        this.profitReportRepository = profitReportRepository;
    }

    public ProfitReportResponse getProfitReport(
            LocalDate fromDate, LocalDate toDate) {

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException(
                    "Both fromDate and toDate are required");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException(
                    "fromDate cannot be after toDate");
        }

        var fromDateTime =
                fromDate.atStartOfDay(SRI_LANKA_ZONE).toInstant();

        var toDateTime =
                toDate.plusDays(1).atStartOfDay(SRI_LANKA_ZONE).toInstant();

        var summary = profitReportRepository.getProfitSummary(
                SaleStatus.COMPLETED, fromDateTime, toDateTime);

        BigDecimal totalCost = profitReportRepository.getTotalCost(
                SaleStatus.COMPLETED, fromDateTime, toDateTime);

        BigDecimal totalRevenue = summary.getTotalRevenue();

        BigDecimal grossProfit = totalRevenue.subtract(totalCost);

        return new ProfitReportResponse(
                fromDate,
                toDate,
                totalRevenue,
                totalCost,
                grossProfit,
                summary.getTotalTransactions()
        );
    }
}