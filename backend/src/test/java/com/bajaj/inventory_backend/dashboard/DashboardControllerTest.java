package com.bajaj.inventory_backend.dashboard;

import com.bajaj.inventory_backend.config.SecurityConfig;
import com.bajaj.inventory_backend.controller.DashboardController;
import com.bajaj.inventory_backend.dto.dashboard.DashboardSummaryResponse;
import com.bajaj.inventory_backend.dto.dashboard.LowStockAlertResponse;
import com.bajaj.inventory_backend.dto.dashboard.RecentActivityResponse;
import com.bajaj.inventory_backend.repository.UserRepository;
import com.bajaj.inventory_backend.security.CustomUserDetailsService;
import com.bajaj.inventory_backend.security.JwtAuthenticationFilter;
import com.bajaj.inventory_backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class
})
class DashboardControllerTest {

    private static final String BASE_URL = "/api/v1/dashboard";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DashboardService dashboardService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void servesAllDashboardResponsesToAnAdmin() throws Exception {
        when(dashboardService.getDashboardSummary()).thenReturn(
                new DashboardSummaryResponse(
                        new BigDecimal("125.50"),
                        new BigDecimal("900.75"),
                        new BigDecimal("450.25"),
                        42,
                        3L
                )
        );
        when(dashboardService.getLowStockProducts()).thenReturn(List.of(
                new LowStockAlertResponse(
                        18L,
                        "Brake Shoe Set",
                        "BRK-018",
                        0,
                        5,
                        "OUT_OF_STOCK"
                )
        ));
        when(dashboardService.getRecentActivities()).thenReturn(List.of(
                new RecentActivityResponse(
                        92L,
                        "STOCK_MOVEMENT",
                        "PURCHASE #41",
                        "PURCHASE_RECEIVE: Purchase receipt",
                        null,
                        Instant.parse("2026-12-24T08:30:00Z")
                )
        ));

        var authenticatedAdmin = user("admin").roles("ADMIN");

        mockMvc.perform(get(BASE_URL + "/summary").with(authenticatedAdmin))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.todaySales").value(125.5))
                .andExpect(jsonPath("$.monthlySales").value(900.75))
                .andExpect(jsonPath("$.purchaseSummary").value(450.25))
                .andExpect(jsonPath("$.totalProducts").value(42))
                .andExpect(jsonPath("$.lowStockCount").value(3));

        mockMvc.perform(get(BASE_URL + "/low-stock").with(authenticatedAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productId").value(18))
                .andExpect(jsonPath("$[0].currentQuantity").value(0))
                .andExpect(jsonPath("$[0].alertStatus").value("OUT_OF_STOCK"));

        mockMvc.perform(get(BASE_URL + "/recent-activity").with(authenticatedAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].activityType").value("STOCK_MOVEMENT"))
                .andExpect(jsonPath("$[0].amount").value(nullValue()))
                .andExpect(jsonPath("$[0].activityDate").value("2026-12-24T08:30:00Z"));
    }

    @Test
    void rejectsUnauthenticatedDashboardRequestsWithCurrentSecurityStatus()
            throws Exception {
        mockMvc.perform(get(BASE_URL + "/summary"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(BASE_URL + "/summary")
                        .header("Authorization", "Bearer invalid"))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsAuthenticatedNonAdminDashboardRequests() throws Exception {
        mockMvc.perform(get(BASE_URL + "/summary")
                        .with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk());
    }
}
