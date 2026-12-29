package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.CurrentStockView;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.StockMovementView;
import org.springframework.data.domain.Page;

public record InventoryReportResponse(
        Page<CurrentStockView> currentStock,
        Page<StockMovementView> stockMovements
) {}