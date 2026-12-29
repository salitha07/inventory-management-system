
package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.CurrentStockView;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportsController {

    private final SalesReportService salesReportService;
    private final PurchaseReportService purchaseReportService;
    private final InventoryReportService inventoryReportService;
    private final ProfitReportService profitReportService;

    public ReportsController(
            SalesReportService salesReportService,
            PurchaseReportService purchaseReportService,
            InventoryReportService inventoryReportService,
            ProfitReportService profitReportService) {

        this.salesReportService = salesReportService;
        this.purchaseReportService = purchaseReportService;
        this.inventoryReportService = inventoryReportService;
        this.profitReportService = profitReportService;
    }

    // Sales date range report
    @GetMapping("/sales")
    public SalesReportResponse salesReport(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return salesReportService.getSalesReport(
                fromDate,
                toDate
        );
    }

    // Daily / Weekly / Monthly sales report
    @GetMapping("/sales/grouped")
    public List<SalesPeriodReportResponse> salesPeriodReport(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate,

            @RequestParam(defaultValue = "day")
            String period) {

        return salesReportService.getSalesPeriodReport(
                fromDate,
                toDate,
                period
        );
    }

    // Purchase report with optional supplier filter
    @GetMapping("/purchases")
    public PurchaseReportResponse purchasesReport(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate,

            @RequestParam(required = false)
            Long supplierId) {

        return purchaseReportService.getPurchaseReport(
                fromDate,
                toDate,
                supplierId
        );
    }

    // Current stock and stock movement report
    @GetMapping("/inventory")
    public InventoryReportResponse inventoryReport(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return inventoryReportService.getInventoryReport(
                page,
                size
        );
    }

    // Low stock report
    @GetMapping("/inventory/low-stock")
    public Page<CurrentStockView> lowStockReport(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        return inventoryReportService.getLowStockReport(
                page,
                size
        );
    }

    // Profit report
    @GetMapping("/profit")
    public ProfitReportResponse profitReport(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate fromDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate toDate) {

        return profitReportService.getProfitReport(
                fromDate,
                toDate
        );
    }
}
