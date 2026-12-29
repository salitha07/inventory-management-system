
package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface SalesReportRepository extends Repository<Sale, Long> {

    @Query("""
        SELECT
            COALESCE(SUM(s.total), 0) AS totalSales,
            COALESCE(SUM(s.discount), 0) AS totalDiscounts,
            COUNT(s) AS totalTransactions
        FROM Sale s
        WHERE s.status = :status
        AND s.saleDate >= :fromDate
        AND s.saleDate < :toDate
        """)
    SalesTotals getSalesTotals(
            @Param("status") SaleStatus status,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query(value = """
        SELECT
            CASE
                WHEN :period = 'day'
                    THEN DATE_TRUNC('day',
                        sale_date AT TIME ZONE 'Asia/Colombo')
                WHEN :period = 'week'
                    THEN DATE_TRUNC('week',
                        sale_date AT TIME ZONE 'Asia/Colombo')
                WHEN :period = 'month'
                    THEN DATE_TRUNC('month',
                        sale_date AT TIME ZONE 'Asia/Colombo')
            END AS period_start,
            COALESCE(SUM(total), 0) AS total_sales,
            COALESCE(SUM(discount), 0) AS total_discounts,
            COUNT(*) AS total_transactions
        FROM sales
        WHERE status = :status
        AND sale_date >= :fromDate
        AND sale_date < :toDate
        GROUP BY 1
        ORDER BY 1
        """, nativeQuery = true)
    List<Object[]> getGroupedSales(
            @Param("status") String status,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            @Param("period") String period
    );

    interface SalesTotals {
        BigDecimal getTotalSales();
        BigDecimal getTotalDiscounts();
        Long getTotalTransactions();
    }
}
