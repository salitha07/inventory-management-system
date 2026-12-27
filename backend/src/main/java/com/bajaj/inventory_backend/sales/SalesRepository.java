package com.bajaj.inventory_backend.sales;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SalesRepository extends JpaRepository<Sale, Long>, JpaSpecificationExecutor<Sale> {

    Optional<Sale> findBySaleNumber(String saleNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Sale s WHERE s.id = :saleId")
    Optional<Sale> findByIdForUpdate(@Param("saleId") Long saleId);

    boolean existsBySaleNumber(String saleNumber);

    Optional<Sale> findTopBySaleNumberStartingWithOrderBySaleNumberDesc(String prefix);
}



