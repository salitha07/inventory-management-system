package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.inventory.core.InventoryOperations;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.AuthenticatedActor;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.MovementContext;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.StockChangeCommand;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
class ReturnInventoryService {

    private final InventoryOperations inventory;
    private final ReturnActorResolver actors;

    ReturnInventoryService(
            InventoryOperations inventory,
            ReturnActorResolver actors) {
        this.inventory = inventory;
        this.actors = actors;
    }

    void restoreReturnedStock(SalesReturn salesReturn) {
        Objects.requireNonNull(salesReturn, "salesReturn");

        User processor = actors.requireReturnUser();

        if (salesReturn.getProcessedBy() == null
                || !Objects.equals(
                        processor.getId(),
                        salesReturn.getProcessedBy().getId())) {
            throw new AccessDeniedException(
                    "Only the authenticated return processor can restore stock");
        }

        if (salesReturn.getId() == null
                || salesReturn.getItems() == null
                || salesReturn.getItems().isEmpty()) {
            throw new IllegalArgumentException(
                    "A persisted return with items is required for stock restoration");
        }

        Map<Long, Integer> quantitiesByProduct = new TreeMap<>();

        for (SalesReturnItem item : salesReturn.getItems()) {
            if (item.getProductId() == null || item.getQuantity() == null
                    || item.getQuantity() <= 0) {
                throw new IllegalArgumentException(
                        "Return item has an invalid product or quantity");
            }

            quantitiesByProduct.merge(
                    item.getProductId(),
                    item.getQuantity(),
                    Math::addExact);
        }

        AuthenticatedActor actor = new AuthenticatedActor(processor.getId());
        String reason = "Accepted sales return " + salesReturn.getReturnNumber();

        for (Map.Entry<Long, Integer> entry : quantitiesByProduct.entrySet()) {
            MovementContext context = new MovementContext(
                    "SALES_RETURN",
                    salesReturn.getId(),
                    reason,
                    actor);

            inventory.returnStock(new StockChangeCommand(
                    entry.getKey(),
                    entry.getValue(),
                    context));
        }
    }
}
