
package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.sales.SaleStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class SalesReportService {

    private static final ZoneId SRI_LANKA_ZONE =
            ZoneId.of("Asia/Colombo");

    private final SalesReportRepository salesReportRepository;

    public SalesReportService(
            SalesReportRepository salesReportRepository) {
        this.salesReportRepository = salesReportRepository;
    }

    // Existing date range report
    public SalesReportResponse getSalesReport(
            LocalDate fromDate,
            LocalDate toDate) {

        validateDates(fromDate, toDate);

        var fromDateTime = fromDate
                .atStartOfDay(SRI_LANKA_ZONE)
                .toInstant();

        var toDateTime = toDate
                .plusDays(1)
                .atStartOfDay(SRI_LANKA_ZONE)
                .toInstant();

        var totals = salesReportRepository.getSalesTotals(
                SaleStatus.COMPLETED,
                fromDateTime,
                toDateTime
        );

        return new SalesReportResponse(
                fromDate,
                toDate,
                totals.getTotalSales(),
                totals.getTotalDiscounts(),
                totals.getTotalTransactions()
        );
    }

    // Daily / Weekly / Monthly report
    public List<SalesPeriodReportResponse> getSalesPeriodReport(
            LocalDate fromDate,
            LocalDate toDate,
            String period) {

        validateDates(fromDate, toDate);

        if (period == null) {
            throw new IllegalArgumentException(
                    "Period is required");
        }

        String normalizedPeriod =
                period.trim().toLowerCase(Locale.ROOT);

        if (!List.of("day", "week", "month")
                .contains(normalizedPeriod)) {
            throw new IllegalArgumentException(
                    "Period must be day, week or month");
        }

        var fromDateTime = fromDate
                .atStartOfDay(SRI_LANKA_ZONE)
                .toInstant();

        var toDateTime = toDate
                .plusDays(1)
                .atStartOfDay(SRI_LANKA_ZONE)
                .toInstant();

        List<Object[]> results =
                salesReportRepository.getGroupedSales(
                        SaleStatus.COMPLETED.name(),
                        fromDateTime,
                        toDateTime,
                        normalizedPeriod
                );

        return results.stream()
                .map(row -> new SalesPeriodReportResponse(
                        getPeriodDate(row[0]),
                        toBigDecimal(row[1]),
                        toBigDecimal(row[2]),
                        ((Number) row[3]).longValue()
                ))
                .toList();
    }

    private void validateDates(
            LocalDate fromDate,
            LocalDate toDate) {

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException(
                    "Both fromDate and toDate are required");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException(
                    "fromDate cannot be after toDate");
        }
    }

    private LocalDate getPeriodDate(Object value) {

        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }

        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }

        throw new IllegalStateException(
                "Unexpected period date type: " +
                (value == null ? "null" : value.getClass().getName()));
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }

        return new BigDecimal(value.toString());
    }
}
