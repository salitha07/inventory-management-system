package com.bajaj.inventory_backend.sales;

import com.bajaj.inventory_backend.common.exception.InsufficientStockException;
import com.bajaj.inventory_backend.inventory.service.InventoryService;
import com.bajaj.inventory_backend.inventory.service.ExchangeReplacementInventoryService;
import com.bajaj.inventory_backend.product.dto.ProductPriceDetails;
import com.bajaj.inventory_backend.product.service.ProductCatalogService;
import com.bajaj.inventory_backend.repository.UserRepository;
import com.bajaj.inventory_backend.sales.dto.SaleItemRequest;
import com.bajaj.inventory_backend.sales.exception.InvalidCheckoutException;
import com.bajaj.inventory_backend.sales.validation.CheckoutValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExchangeReplacementSaleTest {

    @Mock
    private SalesRepository salesRepository;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private ExchangeReplacementInventoryService exchangeReplacementInventoryService;

    @Mock
    private ProductCatalogService productCatalogService;

    @Mock
    private UserRepository userRepository;

    private SalesService salesService;

    @BeforeEach
    void setUp() {
        salesService = new SalesService(
                salesRepository,
                new CheckoutValidator(),
                inventoryService,
                productCatalogService,
                userRepository,
                exchangeReplacementInventoryService
        );
    }

    @Test
    void createsEqualValueReplacementWithNoPayment() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "500.00"));
        when(inventoryService.getCurrentUnitCost(101L))
                .thenReturn(money("300.00"));
        when(salesRepository.save(any(Sale.class)))
                .thenAnswer(invocation -> {
                    Sale sale = invocation.getArgument(0);
                    sale.setId(100L);
                    return sale;
                });

        Sale replacement = salesService.createExchangeReplacementSale(
                null,
                List.of(new SaleItemRequest(101L, 1, money("1.00"))),
                money("500.00"),
                null,
                null,
                null,
                null
        );

        assertEquals(SaleStatus.COMPLETED, replacement.getStatus());
        assertEquals(money("500.00"), replacement.getSubtotal());
        assertEquals(money("0.00"), replacement.getDiscount());
        assertEquals(money("500.00"), replacement.getTotal());
        assertNull(replacement.getPaymentMethod());
        assertNull(replacement.getAmountTendered());
        assertNull(replacement.getChangeDue());
        assertNull(replacement.getPaymentReference());
        assertEquals(true, replacement.isExchangeReplacement());
        assertEquals(money("500.00"),
                replacement.getItems().get(0).getLineTotal());
        InOrder order = inOrder(exchangeReplacementInventoryService, salesRepository);
        order.verify(exchangeReplacementInventoryService)
                .validateStockAvailability(argThat(items ->
                        items.size() == 1
                                && items.get(0).getProductId().equals(101L)
                                && items.get(0).getQuantity().equals(1)));
        order.verify(salesRepository).save(any(Sale.class));
        order.verify(exchangeReplacementInventoryService)
                .deductReplacementSale(replacement);
    }

    @Test
    void createsHigherValueCashReplacementWithCustomerDifference() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "900.00"));
        when(inventoryService.getCurrentUnitCost(101L))
                .thenReturn(money("600.00"));
        when(salesRepository.save(any(Sale.class)))
                .thenAnswer(invocation -> {
                    Sale sale = invocation.getArgument(0);
                    sale.setId(101L);
                    return sale;
                });

        Sale replacement = salesService.createExchangeReplacementSale(
                42L,
                List.of(new SaleItemRequest(101L, 1)),
                money("500.00"),
                PaymentMethod.CASH,
                money("450.00"),
                null,
                null
        );

        assertEquals(42L, replacement.getCustomerId());
        assertEquals(money("900.00"), replacement.getSubtotal());
        assertEquals(money("0.00"), replacement.getDiscount());
        assertEquals(money("900.00"), replacement.getTotal());
        assertEquals(PaymentMethod.CASH, replacement.getPaymentMethod());
        assertEquals(money("450.00"), replacement.getAmountTendered());
        assertEquals(money("50.00"), replacement.getChangeDue());
        assertNull(replacement.getPaymentReference());
        assertEquals(true, replacement.isExchangeReplacement());
        verify(exchangeReplacementInventoryService)
                .validateStockAvailability(any());
    }

    @Test
    void rejectsCashReplacementPaymentReference() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "900.00"));

        assertThrows(
                InvalidCheckoutException.class,
                () -> salesService.createExchangeReplacementSale(
                        42L,
                        List.of(new SaleItemRequest(101L, 1)),
                        money("500.00"),
                        PaymentMethod.CASH,
                        money("450.00"),
                        "CASH-REFERENCE",
                        null
                )
        );

        verify(salesRepository, never()).save(any(Sale.class));
    }

    @Test
    void createsHigherValueNonCashReplacementWithoutTenderDetails() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "900.00"));
        when(inventoryService.getCurrentUnitCost(101L))
                .thenReturn(money("600.00"));
        when(salesRepository.save(any(Sale.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Sale replacement = salesService.createExchangeReplacementSale(
                42L,
                List.of(new SaleItemRequest(101L, 1)),
                money("500.00"),
                PaymentMethod.CARD,
                null,
                "CARD-123",
                null
        );

        assertEquals(PaymentMethod.CARD, replacement.getPaymentMethod());
        assertNull(replacement.getAmountTendered());
        assertNull(replacement.getChangeDue());
        assertEquals("CARD-123", replacement.getPaymentReference());
        assertEquals(money("900.00"), replacement.getTotal());
        assertEquals(money("0.00"), replacement.getDiscount());
    }

    @Test
    void createsLowerValueReplacementWithNoPayment() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "300.00"));
        when(inventoryService.getCurrentUnitCost(101L))
                .thenReturn(money("200.00"));
        when(salesRepository.save(any(Sale.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Sale replacement = salesService.createExchangeReplacementSale(
                42L,
                List.of(new SaleItemRequest(101L, 1)),
                money("500.00"),
                null,
                null,
                null,
                null
        );

        assertEquals(money("300.00"), replacement.getTotal());
        assertEquals(money("0.00"), replacement.getDiscount());
        assertNull(replacement.getPaymentMethod());
        assertNull(replacement.getAmountTendered());
        assertNull(replacement.getChangeDue());
        assertNull(replacement.getPaymentReference());
        assertEquals(true, replacement.isExchangeReplacement());
    }

    @Test
    void doesNotSaveReplacementWhenStockPrecheckFails() {
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "500.00"));
        doThrow(new InsufficientStockException(101L, "Product 101", 2, 1))
                .when(exchangeReplacementInventoryService)
                .validateStockAvailability(any());

        assertThrows(
                InsufficientStockException.class,
                () -> salesService.createExchangeReplacementSale(
                        null,
                        List.of(new SaleItemRequest(101L, 2)),
                        money("500.00"),
                        PaymentMethod.CASH,
                        money("500.00"),
                        null,
                        null
                )
        );

        verify(salesRepository, never()).save(any(Sale.class));
        verify(exchangeReplacementInventoryService, never())
                .deductReplacementSale(any());
    }

    @Test
    void failsClosedWhenExchangeInventoryServiceIsNotConfigured() {
        SalesService unconfigured = new SalesService(
                salesRepository,
                new CheckoutValidator(),
                inventoryService,
                productCatalogService,
                userRepository
        );
        when(productCatalogService.getProductDetails(101L))
                .thenReturn(product(101L, "500.00"));

        assertThrows(
                IllegalStateException.class,
                () -> unconfigured.createExchangeReplacementSale(
                        null,
                        List.of(new SaleItemRequest(101L, 1)),
                        money("500.00"),
                        null,
                        null,
                        null,
                        null
                )
        );

        verify(salesRepository, never()).save(any(Sale.class));
    }

    private ProductPriceDetails product(Long id, String price) {
        return new ProductPriceDetails(
                id,
                "PART-" + id,
                "Product " + id,
                money(price),
                true
        );
    }

    private BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
