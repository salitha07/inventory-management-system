package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(
    name = "sales_return_settlements",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_sales_return_settlements_sales_return",
            columnNames = {"sales_return_id"}
        )
    },
    indexes = {
        @Index(
            name = "idx_sales_return_settlements_replacement_sale",
            columnList = "replacement_sale_id"
        ),
        @Index(
            name = "idx_sales_return_settlements_customer_payment_method",
            columnList = "customer_payment_method"
        ),
        @Index(
            name = "idx_sales_return_settlements_customer_refund_method",
            columnList = "customer_refund_method"
        ),
        @Index(
            name = "idx_sales_return_settlements_created_at",
            columnList = "created_at"
        )
    }
)
public class SalesReturnSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sales_return_id", nullable = false, unique = true)
    private SalesReturn salesReturn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replacement_sale_id", nullable = false)
    private Sale replacementSale;

    @Column(name = "original_sale_credit", nullable = false, precision = 12, scale = 2)
    private BigDecimal originalSaleCredit;

    @Column(name = "replacement_sale_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal replacementSaleTotal;

    @Column(name = "exchange_credit_applied", nullable = false, precision = 12, scale = 2)
    private BigDecimal exchangeCreditApplied;

    @Column(name = "customer_amount_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal customerAmountPaid = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_payment_method", length = 30)
    private PaymentMethod customerPaymentMethod;

    @Column(name = "customer_payment_reference", length = 100)
    private String customerPaymentReference;

    @Column(name = "amount_tendered", precision = 12, scale = 2)
    private BigDecimal amountTendered;

    @Column(name = "change_due", precision = 12, scale = 2)
    private BigDecimal changeDue;

    @Column(name = "customer_refund_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal customerRefundAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_refund_method", length = 30)
    private PaymentMethod customerRefundMethod;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        validate();
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        validate();
        updatedAt = Instant.now();
    }

    public SalesReturnSettlement() {
    }

    public void validate() {
        if (customerPaymentReference != null
                && customerPaymentReference.length() > 100) {
            throw new IllegalArgumentException(
                    "Customer payment reference cannot exceed 100 characters");
        }

        validateRequiredMoney("originalSaleCredit", originalSaleCredit);
        validateRequiredMoney("replacementSaleTotal", replacementSaleTotal);
        validateRequiredMoney("exchangeCreditApplied", exchangeCreditApplied);
        validateRequiredMoney("customerAmountPaid", customerAmountPaid);
        validateRequiredMoney("customerRefundAmount", customerRefundAmount);

        validateScale("amountTendered", amountTendered);
        validateScale("changeDue", changeDue);

        if (replacementSaleTotal.compareTo(
                exchangeCreditApplied.add(customerAmountPaid)) != 0) {
            throw new IllegalArgumentException(
                    "Replacement sale total must equal exchange credit applied plus customer amount paid"
            );
        }

        if (originalSaleCredit.compareTo(
                exchangeCreditApplied.add(customerRefundAmount)) != 0) {
            throw new IllegalArgumentException(
                    "Original sale credit must equal exchange credit applied plus customer refund amount"
            );
        }

        if (customerAmountPaid.signum() == 0) {
            if (customerPaymentMethod != null
                    || customerPaymentReference != null
                    || amountTendered != null
                    || changeDue != null) {
                throw new IllegalArgumentException(
                        "A zero customer payment cannot contain payment details"
                );
            }
        } else {
            if (customerPaymentMethod == null) {
                throw new IllegalArgumentException(
                        "Customer payment method is required when customer amount paid is positive"
                );
            }

            if (customerPaymentMethod == PaymentMethod.CASH) {
                if (amountTendered == null || changeDue == null) {
                    throw new IllegalArgumentException(
                            "Cash payment requires amount tendered and change due"
                    );
                }
                if (amountTendered.signum() < 0
                        || amountTendered.compareTo(customerAmountPaid) < 0) {
                    throw new IllegalArgumentException(
                            "Amount tendered must cover customer amount paid"
                    );
                }
                if (changeDue.signum() < 0
                        || changeDue.compareTo(
                                amountTendered.subtract(customerAmountPaid)) != 0) {
                    throw new IllegalArgumentException(
                            "Change due must equal amount tendered minus customer amount paid"
                    );
                }
            } else if (amountTendered != null || changeDue != null) {
                throw new IllegalArgumentException(
                        "Non-cash payment cannot contain amount tendered or change due"
                );
            }
        }

        if (customerRefundAmount.signum() == 0) {
            if (customerRefundMethod != null) {
                throw new IllegalArgumentException(
                        "Customer refund method is not allowed without a customer refund amount"
                );
            }
        } else if (customerRefundMethod == null) {
            throw new IllegalArgumentException(
                    "Customer refund method is required when customer refund amount is positive"
            );
        }
    }

    private void validateRequiredMoney(String name, BigDecimal value) {
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        validateScale(name, value);
        if (value.signum() < 0) {
            throw new IllegalArgumentException(name + " cannot be negative");
        }
    }

    private void validateScale(String name, BigDecimal value) {
        if (value != null && value.scale() > 2) {
            throw new IllegalArgumentException(
                    name + " must have no more than two decimal places"
            );
        }
    }

    public Long getId() { return id; }
    public SalesReturn getSalesReturn() { return salesReturn; }
    public void setSalesReturn(SalesReturn salesReturn) { this.salesReturn = salesReturn; }
    public Sale getReplacementSale() { return replacementSale; }
    public void setReplacementSale(Sale replacementSale) { this.replacementSale = replacementSale; }
    public BigDecimal getOriginalSaleCredit() { return originalSaleCredit; }
    public void setOriginalSaleCredit(BigDecimal originalSaleCredit) { this.originalSaleCredit = originalSaleCredit; }
    public BigDecimal getReplacementSaleTotal() { return replacementSaleTotal; }
    public void setReplacementSaleTotal(BigDecimal replacementSaleTotal) { this.replacementSaleTotal = replacementSaleTotal; }
    public BigDecimal getExchangeCreditApplied() { return exchangeCreditApplied; }
    public void setExchangeCreditApplied(BigDecimal exchangeCreditApplied) { this.exchangeCreditApplied = exchangeCreditApplied; }
    public BigDecimal getCustomerAmountPaid() { return customerAmountPaid; }
    public void setCustomerAmountPaid(BigDecimal customerAmountPaid) { this.customerAmountPaid = customerAmountPaid; }
    public PaymentMethod getCustomerPaymentMethod() { return customerPaymentMethod; }
    public void setCustomerPaymentMethod(PaymentMethod customerPaymentMethod) { this.customerPaymentMethod = customerPaymentMethod; }
    public String getCustomerPaymentReference() { return customerPaymentReference; }
    public void setCustomerPaymentReference(String customerPaymentReference) { this.customerPaymentReference = customerPaymentReference; }
    public BigDecimal getAmountTendered() { return amountTendered; }
    public void setAmountTendered(BigDecimal amountTendered) { this.amountTendered = amountTendered; }
    public BigDecimal getChangeDue() { return changeDue; }
    public void setChangeDue(BigDecimal changeDue) { this.changeDue = changeDue; }
    public BigDecimal getCustomerRefundAmount() { return customerRefundAmount; }
    public void setCustomerRefundAmount(BigDecimal customerRefundAmount) { this.customerRefundAmount = customerRefundAmount; }
    public PaymentMethod getCustomerRefundMethod() { return customerRefundMethod; }
    public void setCustomerRefundMethod(PaymentMethod customerRefundMethod) { this.customerRefundMethod = customerRefundMethod; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
