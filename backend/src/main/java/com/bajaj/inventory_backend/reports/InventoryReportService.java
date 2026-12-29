
package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.inventory.core.InventoryQueries;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.*;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InventoryReportService {

    private final InventoryQueries inventoryQueries;

    public InventoryReportService(InventoryQueries inventoryQueries) {
        this.inventoryQueries = inventoryQueries;
    }

    // Current stock and stock movement report
    public InventoryReportResponse getInventoryReport(int page, int size) {

        PageQuery pageQuery = new PageQuery(page, size);

        CurrentStockQuery stockQuery =
                new CurrentStockQuery(null, null, true, false);

        StockMovementQuery movementQuery =
                new StockMovementQuery(null, null, null, null, null, null, null);

        Page<CurrentStockView> currentStock =
                inventoryQueries.searchCurrentStock(
                        null, stockQuery, pageQuery);

        Page<StockMovementView> stockMovements =
                inventoryQueries.searchStockMovements(
                        movementQuery, pageQuery);

        return new InventoryReportResponse(
                currentStock,
                stockMovements
        );
    }

    // Low stock report
    public Page<CurrentStockView> getLowStockReport(int page, int size) {

        PageQuery pageQuery = new PageQuery(page, size);

        CurrentStockQuery lowStockQuery =
                new CurrentStockQuery(null, null, true, true);

        return inventoryQueries.searchCurrentStock(
                null, lowStockQuery, pageQuery);
    }
}
