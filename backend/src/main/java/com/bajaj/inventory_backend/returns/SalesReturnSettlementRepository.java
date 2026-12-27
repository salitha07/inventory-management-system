package com.bajaj.inventory_backend.returns;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SalesReturnSettlementRepository
        extends JpaRepository<SalesReturnSettlement, Long> {

    Optional<SalesReturnSettlement> findBySalesReturn_Id(Long salesReturnId);

    Optional<SalesReturnSettlement> findByReplacementSale_Id(Long replacementSaleId);

    boolean existsBySalesReturn_Id(Long salesReturnId);

    boolean existsByReplacementSale_Id(Long replacementSaleId);
}
