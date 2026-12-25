package com.bajaj.inventory_backend.inventory.service;

import com.bajaj.inventory_backend.common.exception.InsufficientStockException;
import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.inventory.core.InventoryOperations;
import com.bajaj.inventory_backend.inventory.core.InventoryQueries;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.AuthenticatedActor;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.CurrentStockView;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.MovementContext;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.StockChangeCommand;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.dto.SaleItemRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeReplacementInventoryServiceTest {

    @Mock
    private InventoryQueries queries;

    @Mock
    private InventoryOperations operations;

    @Mock
    private SalesStockActorResolver actors;

    private final AuthenticatedActor actor = new AuthenticatedActor(42L);
    private ExchangeReplacementInventoryService service;

    @BeforeEach
    void setUp() {
        service = new ExchangeReplacementInventoryService(queries, operations, actors);
    }

    @AfterEach
    void clearTransactionState() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    @Test
    void rejectsUnavailableReplacementBeforeAnyMovement() {
        when(queries.getCurrentStock(101L))
                .thenReturn(stock(101L, "Part 101", 1));

        InsufficientStockException failure = assertThrows(
                InsufficientStockException.class,
                () -> service.validateStockAvailability(
                        List.of(new SaleItemRequest(101L, 2))
                )
        );

        assertEquals(1, failure.getAvailableQuantity());
        verifyNoInteractions(operations);
    }

    @Test
    void deductsReplacementItemsInProductOrderWithSaleMovementReferences() {
        Sale sale = replacementSale();
        sale.addItem(new SaleItem(sale, 205L, 1, money("20.00"), money("0.00"), money("20.00")));
        sale.addItem(new SaleItem(sale, 101L, 2, money("10.00"), money("0.00"), money("20.00")));
        when(actors.requireCheckoutActor()).thenReturn(actor);
        when(queries.getCurrentStock(101L)).thenReturn(stock(101L, "Part 101", 8));
        when(queries.getCurrentStock(205L)).thenReturn(stock(205L, "Part 205", 4));
        TransactionSynchronizationManager.setActualTransactionActive(true);

        service.deductReplacementSale(sale);

        InOrder order = inOrder(operations);
        order.verify(operations).deductStock(new StockChangeCommand(
                101L,
                2,
                new MovementContext("SALE", 700L, "Exchange replacement sale", actor)
        ));
        order.verify(operations).deductStock(new StockChangeCommand(
                205L,
                1,
                new MovementContext("SALE", 700L, "Exchange replacement sale", actor)
        ));
    }

    @Test
    void mapsLockedStockShortageToInsufficientStockException() {
        Sale sale = replacementSale();
        sale.addItem(new SaleItem(sale, 101L, 3, money("10.00"), money("0.00"), money("30.00")));
        when(actors.requireCheckoutActor()).thenReturn(actor);
        when(queries.getCurrentStock(101L)).thenReturn(stock(101L, "Part 101", 5));
        when(operations.deductStock(new StockChangeCommand(
                101L,
                3,
                new MovementContext("SALE", 700L, "Exchange replacement sale", actor)
        ))).thenThrow(new InventoryOperations.InsufficientStock(101L, 1, 3));
        TransactionSynchronizationManager.setActualTransactionActive(true);

        InsufficientStockException failure = assertThrows(
                InsufficientStockException.class,
                () -> service.deductReplacementSale(sale)
        );

        assertEquals(1, failure.getAvailableQuantity());
        verify(operations).deductStock(new StockChangeCommand(
                101L,
                3,
                new MovementContext("SALE", 700L, "Exchange replacement sale", actor)
        ));
        verify(operations, never()).returnStock(org.mockito.ArgumentMatchers.any());
    }

    private Sale replacementSale() {
        Sale sale = new Sale();
        sale.setId(700L);
        sale.setStatus(SaleStatus.COMPLETED);
        sale.setExchangeReplacement(true);
        User creator = mock(User.class);
        when(creator.getId()).thenReturn(actor.userId());
        sale.setCreatedBy(creator);
        return sale;
    }

    private CurrentStockView stock(Long productId, String name, int quantity) {
        return new CurrentStockView(
                productId,
                "PART-" + productId,
                name,
                1L,
                true,
                quantity,
                null
        );
    }

    private java.math.BigDecimal money(String amount) {
        return new java.math.BigDecimal(amount);
    }
}
