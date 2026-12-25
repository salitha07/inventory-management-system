package com.bajaj.inventory_backend.dashboard;

import com.bajaj.inventory_backend.dto.dashboard.LowStockAlertResponse;
import com.bajaj.inventory_backend.dto.dashboard.RecentActivityResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private DashboardRepository dashboardRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void shouldBuildSummaryFromDashboardRepositoryValues() {
        when(dashboardRepository.getTodaySales())
                .thenReturn(new BigDecimal("125.50"));
        when(dashboardRepository.getMonthlySales())
                .thenReturn(new BigDecimal("900.75"));
        when(dashboardRepository.getPurchaseSummary())
                .thenReturn(new BigDecimal("450.25"));
        when(dashboardRepository.getTotalProducts())
                .thenReturn(42L);
        when(dashboardRepository.getLowStockCount())
                .thenReturn(3L);

        var summary = dashboardService.getDashboardSummary();

        assertEquals(new BigDecimal("125.50"), summary.getTodaySales());
        assertEquals(new BigDecimal("900.75"), summary.getMonthlySales());
        assertEquals(new BigDecimal("450.25"), summary.getPurchaseSummary());
        assertEquals(42L, summary.getTotalProducts());
        assertEquals(3L, summary.getLowStockCount());
    }

    @Test
    void shouldReturnEmptyCollectionsFromRepositoryWithoutInventingRecords() {
        when(dashboardRepository.getLowStockProducts()).thenReturn(List.of());
        when(dashboardRepository.getRecentActivities()).thenReturn(List.of());

        List<LowStockAlertResponse> alerts =
                dashboardService.getLowStockProducts();
        List<RecentActivityResponse> activities =
                dashboardService.getRecentActivities();

        assertEquals(List.of(), alerts);
        assertEquals(List.of(), activities);
        verify(dashboardRepository).getLowStockProducts();
        verify(dashboardRepository).getRecentActivities();
    }
}
