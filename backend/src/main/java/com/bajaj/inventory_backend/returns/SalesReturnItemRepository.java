package com.bajaj.inventory_backend.returns;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalesReturnItemRepository extends JpaRepository<SalesReturnItem, Long> {

    @Query("""
        SELECT COALESCE(SUM(item.quantity), 0)
        FROM SalesReturnItem item
        WHERE item.saleItem.id = :saleItemId
        AND item.salesReturn.status = :status
        """)
    Long sumQuantityBySaleItemIdAndStatus(
            @Param("saleItemId") Long saleItemId,
            @Param("status") SalesReturn.ReturnStatus status
    );

    @Query("""
        SELECT COALESCE(SUM(item.quantity), 0)
        FROM SalesReturnItem item
        WHERE item.saleItem.id = :saleItemId
        AND item.salesReturn.status = :status
        AND item.salesReturn.returnType = :returnType
        """)
    Long sumQuantityBySaleItemIdAndStatusAndReturnType(
            @Param("saleItemId") Long saleItemId,
            @Param("status") SalesReturn.ReturnStatus status,
            @Param("returnType") SalesReturn.ReturnType returnType
    );
    @Query("""
        SELECT COALESCE(SUM(item.lineRefundAmount), 0)
        FROM SalesReturnItem item
        WHERE item.saleItem.id = :saleItemId
        AND item.salesReturn.status = :status
        AND item.salesReturn.returnType = :returnType
        """)
    java.math.BigDecimal sumRefundAmountBySaleItemIdAndStatusAndReturnType(
            @Param("saleItemId") Long saleItemId,
            @Param("status") SalesReturn.ReturnStatus status,
            @Param("returnType") SalesReturn.ReturnType returnType
    );
}