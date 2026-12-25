
package com.bajaj.inventory_backend.dashboard;

import com.bajaj.inventory_backend.dto.dashboard.LowStockAlertResponse;
import com.bajaj.inventory_backend.dto.dashboard.RecentActivityResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Repository
public class DashboardRepository {

    private final JdbcTemplate jdbcTemplate;

    public DashboardRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    // Today's completed sales
    public BigDecimal getTodaySales() {
        String sql = """
                SELECT COALESCE(SUM(total), 0)
                FROM sales
                WHERE status = 'COMPLETED'
                  AND sale_date >= CURRENT_DATE
                  AND sale_date < CURRENT_DATE + INTERVAL '1 day'
                """;

        return jdbcTemplate.queryForObject(sql, BigDecimal.class);
    }

    // Current month's completed sales
    public BigDecimal getMonthlySales() {
        String sql = """
                SELECT COALESCE(SUM(total), 0)
                FROM sales
                WHERE status = 'COMPLETED'
                  AND sale_date >= DATE_TRUNC('month', CURRENT_DATE)
                  AND sale_date < DATE_TRUNC('month', CURRENT_DATE)
                                      + INTERVAL '1 month'
                """;

        return jdbcTemplate.queryForObject(sql, BigDecimal.class);
    }

    // Total products
    public long getTotalProducts() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products",
                Long.class
        );

        return count != null ? count : 0L;
    }

    // Total received purchase value
    public BigDecimal getPurchaseSummary() {
        String sql = """
                SELECT COALESCE(SUM(total), 0)
                FROM purchases
                WHERE status = 'RECEIVED'
                """;

        return jdbcTemplate.queryForObject(sql, BigDecimal.class);
    }

    // Total products at or below reorder level
    public long getLowStockCount() {
        String sql = """
                SELECT COUNT(*)
                FROM inventory_stock s
                JOIN products p ON p.id = s.product_id
                WHERE p.active = TRUE
                  AND s.reorder_level IS NOT NULL
                  AND s.quantity <= s.reorder_level
                """;

        Long count = jdbcTemplate.queryForObject(sql, Long.class);

        return count != null ? count : 0L;
    }

    // Low stock alerts ordered by severity, then product name
    public List<LowStockAlertResponse> getLowStockProducts() {
        String sql = """
                SELECT p.id,
                       p.product_name,
                       p.product_code,
                       s.quantity,
                       s.reorder_level,
                       CASE
                           WHEN s.quantity = 0 THEN 'OUT_OF_STOCK'
                           WHEN s.quantity < s.reorder_level THEN 'LOW_STOCK'
                           WHEN s.quantity = s.reorder_level THEN 'REORDER_LEVEL'
                       END AS alert_status
                FROM products p
                JOIN inventory_stock s ON s.product_id = p.id
                WHERE p.active = TRUE
                  AND s.reorder_level IS NOT NULL
                  AND s.quantity <= s.reorder_level
                ORDER BY
                    CASE
                        WHEN s.quantity = 0 THEN 1
                        WHEN s.quantity < s.reorder_level THEN 2
                        WHEN s.quantity = s.reorder_level THEN 3
                    END ASC,
                    p.product_name ASC
                """;

        return jdbcTemplate.query(sql, (rs, rowNum) ->
                new LowStockAlertResponse(
                        rs.getLong("id"),
                        rs.getString("product_name"),
                        rs.getString("product_code"),
                        rs.getInt("quantity"),
                        rs.getInt("reorder_level"),
                        rs.getString("alert_status")
                )
        );
    }

    // Recent sales, purchases and stock movements
    public List<RecentActivityResponse> getRecentActivities() {
        String sql = """
                SELECT id,
                       activity_type,
                       reference_number,
                       description,
                       amount,
                       activity_date
                FROM (
                    (SELECT id,
                            'SALE' AS activity_type,
                            sale_number AS reference_number,
                            'Sale status: ' || status AS description,
                            total AS amount,
                            sale_date::TIMESTAMPTZ AS activity_date
                     FROM sales
                     ORDER BY sale_date DESC, id DESC
                     LIMIT 10)

                    UNION ALL

                    (SELECT id,
                            'PURCHASE' AS activity_type,
                            purchase_number AS reference_number,
                            'Purchase status: ' || status AS description,
                            total AS amount,
                            purchase_date::TIMESTAMPTZ AS activity_date
                     FROM purchases
                     ORDER BY purchase_date DESC, id DESC
                     LIMIT 10)

                    UNION ALL

                    (SELECT id,
                            'STOCK_MOVEMENT' AS activity_type,
                            reference_type ||
                                COALESCE(' #' || reference_id::TEXT, '')
                                AS reference_number,
                            movement_type || ': ' || reason AS description,
                            NULL::NUMERIC AS amount,
                            created_at::TIMESTAMPTZ AS activity_date
                     FROM stock_movements
                     ORDER BY created_at DESC, id DESC
                     LIMIT 10)
                ) activities
                ORDER BY activity_date DESC, id DESC, activity_type ASC
                LIMIT 10
                """;

        return jdbcTemplate.query(sql, (rs, rowNum) ->
                new RecentActivityResponse(
                        rs.getLong("id"),
                        rs.getString("activity_type"),
                        rs.getString("reference_number"),
                        rs.getString("description"),
                        rs.getBigDecimal("amount"),
                        rs.getTimestamp("activity_date").toInstant()
                )
        );
    }
}
