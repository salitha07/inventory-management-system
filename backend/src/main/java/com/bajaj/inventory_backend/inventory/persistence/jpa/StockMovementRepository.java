package com.bajaj.inventory_backend.inventory.persistence.jpa;

import com.bajaj.inventory_backend.inventory.domain.MovementKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long>, JpaSpecificationExecutor<StockMovement> {
    boolean existsByReferenceTypeAndReferenceIdAndProductIdAndMovementType(
            String referenceType,
            Long referenceId,
            Long productId,
            MovementKind movementType
    );
}

