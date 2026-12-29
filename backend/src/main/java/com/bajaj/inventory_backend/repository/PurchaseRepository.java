
package com.bajaj.inventory_backend.repository;

import com.bajaj.inventory_backend.purchase.Purchase;
import com.bajaj.inventory_backend.purchase.PurchaseStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface PurchaseRepository
        extends JpaRepository<Purchase, Long> {

    Optional<Purchase> findByPurchaseNumber(String purchaseNumber);

    // Search purchases
    @Query("""
        SELECT p FROM Purchase p
        WHERE (:purchaseNumber IS NULL
            OR LOWER(p.purchaseNumber)
            LIKE LOWER(CONCAT('%', :purchaseNumber, '%')))
        AND (:supplierId IS NULL OR p.supplierId = :supplierId)
        AND (:status IS NULL OR p.status = :status)
        AND (CAST(:fromDate AS date) IS NULL
            OR p.purchaseDate >= :fromDate)
        AND (CAST(:toDate AS date) IS NULL
            OR p.purchaseDate <= :toDate)
        ORDER BY p.purchaseDate DESC, p.id DESC
        """)
    List<Purchase> searchPurchases(
            @Param("purchaseNumber") String purchaseNumber,
            @Param("supplierId") Long supplierId,
            @Param("status") PurchaseStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    // Purchase report summary with optional supplier filter
    @Query("""
        SELECT
            COALESCE(SUM(p.total), 0) AS totalPurchases,
            COALESCE(SUM(p.discount), 0) AS totalDiscounts,
            COUNT(p) AS totalTransactions
        FROM Purchase p
        WHERE p.status = :status
        AND p.purchaseDate >= :fromDate
        AND p.purchaseDate <= :toDate
        AND (:supplierId IS NULL OR p.supplierId = :supplierId)
        """)
    PurchaseTotals getPurchaseTotals(
            @Param("status") PurchaseStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("supplierId") Long supplierId
    );

    interface PurchaseTotals {
        BigDecimal getTotalPurchases();
        BigDecimal getTotalDiscounts();
        Long getTotalTransactions();
    }

    // Find purchase with database lock
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Purchase p WHERE p.id = :id")
    Optional<Purchase> findByIdForUpdate(
            @Param("id") Long id
    );
}
