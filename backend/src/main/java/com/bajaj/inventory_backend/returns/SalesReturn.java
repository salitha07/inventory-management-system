package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
    name = "sales_returns",
    indexes = {
        @Index(name = "idx_sales_returns_sale_id", columnList = "sale_id"),
        @Index(name = "idx_sales_returns_return_date", columnList = "return_date"),
        @Index(name = "idx_sales_returns_status", columnList = "status")
    }
)
public class SalesReturn {

    public enum ReturnType {
        REFUND,
        EXCHANGE
    }

    public enum ReturnStatus {
        ACCEPTED,
        REJECTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "return_number", nullable = false, unique = true, length = 32)
    private String returnNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sale_id", nullable = false)
    private Sale sale;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_type", nullable = false, length = 20)
    private ReturnType returnType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReturnStatus status = ReturnStatus.ACCEPTED;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_method", length = 30)
    private PaymentMethod refundMethod;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exchange_sale_id")
    private Sale exchangeSale;

    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by", nullable = false)
    private User processedBy;

    @Column(name = "return_date", nullable = false)
    private Instant returnDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(
        mappedBy = "salesReturn",
        cascade = CascadeType.ALL,
        orphanRemoval = true
    )
    private List<SalesReturnItem> items = new ArrayList<>();

    @OneToOne(
        mappedBy = "salesReturn",
        fetch = FetchType.LAZY
    )
    private SalesReturnSettlement settlement;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (returnDate == null) {
            returnDate = now;
        }

        if (createdAt == null) {
            createdAt = now;
        }

        if (refundAmount == null) {
            refundAmount = BigDecimal.ZERO;
        }
    }

    public SalesReturn() {
    }

    public void addItem(SalesReturnItem item) {
        items.add(item);
        item.setSalesReturn(this);
    }

    public void removeItem(SalesReturnItem item) {
        items.remove(item);
        item.setSalesReturn(null);
    }

    public Long getId() { return id; }
    public String getReturnNumber() { return returnNumber; }
    public void setReturnNumber(String returnNumber) { this.returnNumber = returnNumber; }
    public Sale getSale() { return sale; }
    public void setSale(Sale sale) { this.sale = sale; }
    public ReturnType getReturnType() { return returnType; }
    public void setReturnType(ReturnType returnType) { this.returnType = returnType; }
    public ReturnStatus getStatus() { return status; }
    public void setStatus(ReturnStatus status) { this.status = status; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public void setRefundAmount(BigDecimal refundAmount) { this.refundAmount = refundAmount; }
    public PaymentMethod getRefundMethod() { return refundMethod; }
    public void setRefundMethod(PaymentMethod refundMethod) { this.refundMethod = refundMethod; }
    public Sale getExchangeSale() { return exchangeSale; }
    public void setExchangeSale(Sale exchangeSale) { this.exchangeSale = exchangeSale; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String requestHash) { this.requestHash = requestHash; }
    public User getProcessedBy() { return processedBy; }
    public void setProcessedBy(User processedBy) { this.processedBy = processedBy; }
    public Instant getReturnDate() { return returnDate; }
    public void setReturnDate(Instant returnDate) { this.returnDate = returnDate; }
    public Instant getCreatedAt() { return createdAt; }
    public List<SalesReturnItem> getItems() { return items; }
    public void setItems(List<SalesReturnItem> items) { this.items = items; }
    public SalesReturnSettlement getSettlement() { return settlement; }
    public void setSettlement(SalesReturnSettlement settlement) { this.settlement = settlement; }
}