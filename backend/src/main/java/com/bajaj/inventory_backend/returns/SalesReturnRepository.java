package com.bajaj.inventory_backend.returns;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SalesReturnRepository extends JpaRepository<SalesReturn, Long> {

    Optional<SalesReturn> findByReturnNumber(String returnNumber);

    boolean existsByReturnNumber(String returnNumber);

    List<SalesReturn> findBySale_IdOrderByReturnDateDesc(Long saleId);

    Page<SalesReturn> findAllByOrderByReturnDateDesc(Pageable pageable);
    Optional<SalesReturn> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM SalesReturn r WHERE r.id = :returnId")
    Optional<SalesReturn> findByIdForUpdate(@Param("returnId") Long returnId);
}