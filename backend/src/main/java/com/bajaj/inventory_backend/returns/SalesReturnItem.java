package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.SaleItem;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
    name = "sales_return_items",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_sales_return_items_return_sale_item",
            columnNames = {"return_id", "sale_item_id"}
        )
    },
    indexes = {
        @Index(name = "idx_sales_return_items_sale_item_id", columnList = "sale_item_id"),
        @Index(name = "idx_sales_return_items_product_id", columnList = "product_id")
    }
)
public class SalesReturnItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "return_id", nullable = false)
    private SalesReturn salesReturn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sale_item_id", nullable = false)
    private SaleItem saleItem;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitRefundAmount;

    @Column(name = "line_refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineRefundAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public SalesReturnItem() {
    }

    public Long getId() { return id; }
    public SalesReturn getSalesReturn() { return salesReturn; }
    public void setSalesReturn(SalesReturn salesReturn) { this.salesReturn = salesReturn; }
    public SaleItem getSaleItem() { return saleItem; }
    public void setSaleItem(SaleItem saleItem) { this.saleItem = saleItem; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public BigDecimal getUnitRefundAmount() { return unitRefundAmount; }
    public void setUnitRefundAmount(BigDecimal unitRefundAmount) { this.unitRefundAmount = unitRefundAmount; }
    public BigDecimal getLineRefundAmount() { return lineRefundAmount; }
    public void setLineRefundAmount(BigDecimal lineRefundAmount) { this.lineRefundAmount = lineRefundAmount; }
    public Instant getCreatedAt() { return createdAt; }
}