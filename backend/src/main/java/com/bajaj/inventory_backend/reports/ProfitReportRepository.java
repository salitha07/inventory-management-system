package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;

public interface ProfitReportRepository extends Repository<Sale, Long> {

    @Query("""
        SELECT
            COALESCE(SUM(s.total), 0) AS totalRevenue,
            COUNT(s) AS totalTransactions
        FROM Sale s
        WHERE s.status = :status
        AND s.saleDate >= :fromDate
        AND s.saleDate < :toDate
        """)
    ProfitSummary getProfitSummary(
            @Param("status") SaleStatus status,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query("""
        SELECT COALESCE(SUM(si.quantity * si.unitCostSnapshot), 0)
        FROM SaleItem si
        WHERE si.sale.status = :status
        AND si.sale.saleDate >= :fromDate
        AND si.sale.saleDate < :toDate
        """)
    BigDecimal getTotalCost(
            @Param("status") SaleStatus status,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    interface ProfitSummary {
        BigDecimal getTotalRevenue();
        Long getTotalTransactions();
    }
}