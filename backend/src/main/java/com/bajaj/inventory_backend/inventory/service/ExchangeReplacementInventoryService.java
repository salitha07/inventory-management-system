package com.bajaj.inventory_backend.inventory.service;

import com.bajaj.inventory_backend.common.exception.InsufficientStockException;
import com.bajaj.inventory_backend.common.exception.ProductNotFoundException;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.inventory.core.InventoryOperations;
import com.bajaj.inventory_backend.inventory.core.InventoryQueries;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.AuthenticatedActor;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.CurrentStockView;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.MovementContext;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.StockChangeCommand;
import com.bajaj.inventory_backend.inventory.persistence.StockPersistenceException;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.dto.SaleItemRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class ExchangeReplacementInventoryService {
    private final InventoryQueries queries;
    private final InventoryOperations operations;
    private final SalesStockActorResolver actors;

    public ExchangeReplacementInventoryService(
            InventoryQueries queries,
            InventoryOperations operations,
            SalesStockActorResolver actors) {
        this.queries = Objects.requireNonNull(queries);
        this.operations = Objects.requireNonNull(operations);
        this.actors = Objects.requireNonNull(actors);
    }

    public void validateStockAvailability(List<SaleItemRequest> replacementItems) {
        if (replacementItems == null || replacementItems.isEmpty()) {
            throw new IllegalArgumentException("Replacement items are required");
        }

        for (SaleItemRequest item : replacementItems) {
            validateItem(item);
            CurrentStockView stock = activeStock(item.getProductId());
            if (stock.quantity() < item.getQuantity()) {
                throw new InsufficientStockException(
                        item.getProductId(),
                        stock.productName(),
                        item.getQuantity(),
                        stock.quantity());
            }
        }
    }

    public void deductReplacementSale(Sale replacementSale) {
        Objects.requireNonNull(replacementSale, "replacementSale");
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException(
                    "Exchange replacement stock deduction requires the caller's write transaction");
        }
        if (replacementSale.getId() == null
                || replacementSale.getId() <= 0
                || replacementSale.getStatus() != SaleStatus.COMPLETED
                || !replacementSale.isExchangeReplacement()) {
            throw new IllegalStateException(
                    "Stock deduction requires a persisted completed exchange replacement sale");
        }

        List<SaleItem> items = new ArrayList<>(replacementSale.getItems());
        if (items.isEmpty()) {
            throw new IllegalArgumentException(
                    "Exchange replacement sale must contain items");
        }
        items.forEach(this::validateItem);
        items.sort(Comparator.comparing(SaleItem::getProductId));

        AuthenticatedActor actor = actors.requireCheckoutActor();
        User createdBy = replacementSale.getCreatedBy();
        if (createdBy == null || !Objects.equals(createdBy.getId(), actor.userId())) {
            throw new AccessDeniedException(
                    "Exchange replacement sale actor does not match the authenticated user");
        }

        for (SaleItem item : items) {
            CurrentStockView stock = activeStock(item.getProductId());
            MovementContext context = new MovementContext(
                    "SALE",
                    replacementSale.getId(),
                    "Exchange replacement sale",
                    actor);
            try {
                operations.deductStock(new StockChangeCommand(
                        item.getProductId(),
                        item.getQuantity(),
                        context));
            } catch (InventoryOperations.InsufficientStock exception) {
                throw new InsufficientStockException(
                        item.getProductId(),
                        stock.productName(),
                        item.getQuantity(),
                        exception.available());
            } catch (StockPersistenceException exception) {
                throw mapMissingProduct(item.getProductId(), exception);
            }
        }
    }

    private CurrentStockView activeStock(Long productId) {
        CurrentStockView stock;
        try {
            stock = queries.getCurrentStock(productId);
        } catch (StockPersistenceException exception) {
            throw mapMissingProduct(productId, exception);
        }
        if (!stock.active()) {
            throw new ProductNotFoundException(productId);
        }
        return stock;
    }

    private RuntimeException mapMissingProduct(
            Long productId,
            StockPersistenceException exception) {
        if (exception.reason() == StockPersistenceException.Reason.PRODUCT_NOT_FOUND) {
            return new ProductNotFoundException(productId);
        }
        return exception;
    }

    private void validateItem(SaleItemRequest item) {
        if (item == null
                || item.getProductId() == null
                || item.getProductId() <= 0
                || item.getQuantity() == null
                || item.getQuantity() <= 0) {
            throw new IllegalArgumentException(
                    "Replacement item product ID and quantity must be positive");
        }
    }

    private void validateItem(SaleItem item) {
        if (item == null
                || item.getProductId() == null
                || item.getProductId() <= 0
                || item.getQuantity() == null
                || item.getQuantity() <= 0) {
            throw new IllegalArgumentException(
                    "Replacement sale item product ID and quantity must be positive");
        }
    }
}
