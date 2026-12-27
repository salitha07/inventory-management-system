package com.bajaj.inventory_backend.dashboard;

import com.bajaj.inventory_backend.dto.dashboard.LowStockAlertResponse;
import com.bajaj.inventory_backend.dto.dashboard.RecentActivityResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private DashboardRepository dashboardRepository;

    @BeforeEach
    void setUp() {
        dashboardRepository = new DashboardRepository(jdbcTemplate);
    }

    @Test
    void shouldUseCompletedSalesAndReceivedPurchasesForSummaryTotals() {
        when(jdbcTemplate.queryForObject(anyString(), eq(BigDecimal.class)))
                .thenReturn(
                        new BigDecimal("125.50"),
                        new BigDecimal("900.75"),
                        new BigDecimal("450.25")
                );

        assertEquals(
                new BigDecimal("125.50"),
                dashboardRepository.getTodaySales()
        );
        assertEquals(
                new BigDecimal("900.75"),
                dashboardRepository.getMonthlySales()
        );
        assertEquals(
                new BigDecimal("450.25"),
                dashboardRepository.getPurchaseSummary()
        );

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(3))
                .queryForObject(sqlCaptor.capture(), eq(BigDecimal.class));

        List<String> queries = sqlCaptor.getAllValues();
        assertTrue(queries.get(0).contains("status = 'COMPLETED'"));
        assertTrue(queries.get(0).contains("CURRENT_DATE"));
        assertTrue(queries.get(1).contains("DATE_TRUNC('month'"));
        assertTrue(queries.get(1).contains("status = 'COMPLETED'"));
        assertTrue(queries.get(2).contains("status = 'RECEIVED'"));
        queries.forEach(query ->
                assertTrue(query.contains("COALESCE(SUM(total), 0)"))
        );
    }

    @Test
    void shouldReturnProductAndLowStockCountsAndFilterInactiveProducts() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class)))
                .thenReturn(42L, 3L);

        assertEquals(42L, dashboardRepository.getTotalProducts());
        assertEquals(3L, dashboardRepository.getLowStockCount());

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(2))
                .queryForObject(sqlCaptor.capture(), eq(Long.class));

        assertTrue(sqlCaptor.getAllValues().get(1).contains("p.active = TRUE"));
        assertTrue(sqlCaptor.getAllValues().get(1).contains("s.quantity <= s.reorder_level"));
        assertTrue(sqlCaptor.getAllValues().get(1).contains("COUNT(*)"));
    }

    @Test
    void shouldReturnZeroWhenProductCountQueryReturnsNull() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class)))
                .thenReturn(null);

        assertEquals(0L, dashboardRepository.getTotalProducts());
        assertEquals(0L, dashboardRepository.getLowStockCount());
    }

    @Test
    void shouldReturnEmptyAlertsAndQuerySeverityInStableOrder() {
        when(jdbcTemplate.query(
                anyString(),
                any(RowMapper.class)
        )).thenReturn(List.of());

        List<LowStockAlertResponse> alerts =
                dashboardRepository.getLowStockProducts();

        assertEquals(List.of(), alerts);

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class));
        String query = sqlCaptor.getValue();

        assertTrue(query.contains("p.active = TRUE"));
        assertTrue(query.contains("s.reorder_level IS NOT NULL"));
        assertTrue(query.contains("s.quantity <= s.reorder_level"));
        assertTrue(query.contains("WHEN s.quantity = 0 THEN 'OUT_OF_STOCK'"));
        assertTrue(query.contains("WHEN s.quantity < s.reorder_level THEN 'LOW_STOCK'"));
        assertTrue(query.contains("WHEN s.quantity = s.reorder_level THEN 'REORDER_LEVEL'"));
        assertTrue(query.contains("p.product_name ASC"));
    }

    @Test
    void shouldReturnEmptyRecentActivityAndLimitNewestResults() {
        when(jdbcTemplate.query(
                anyString(),
                any(RowMapper.class)
        )).thenReturn(List.of());

        List<RecentActivityResponse> activities =
                dashboardRepository.getRecentActivities();

        assertEquals(List.of(), activities);

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class));
        String query = sqlCaptor.getValue();

        assertTrue(query.contains("'SALE' AS activity_type"));
        assertTrue(query.contains("'PURCHASE' AS activity_type"));
        assertTrue(query.contains("'STOCK_MOVEMENT' AS activity_type"));
        assertTrue(query.contains("NULL::NUMERIC AS amount"));
        assertTrue(query.contains(
                "ORDER BY activity_date DESC, id DESC, activity_type ASC"
        ));
        assertTrue(query.contains("LIMIT 10"));
        assertEquals(4, query.split("LIMIT 10", -1).length - 1);
    }
}
