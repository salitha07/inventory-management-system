package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.AuthenticatedActor;
import com.bajaj.inventory_backend.inventory.core.InventoryPorts.OperationPolicy;
import com.bajaj.inventory_backend.inventory.dto.InventoryContracts.StockChangeCommand;
import com.bajaj.inventory_backend.inventory.domain.MovementKind;
import com.bajaj.inventory_backend.inventory.persistence.jpa.StockMovementRepository;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
class ReturnOperationPolicy implements OperationPolicy {

    private final SalesReturnRepository returns;
    private final StockMovementRepository movements;
    private final ReturnActorResolver actors;

    ReturnOperationPolicy(
            SalesReturnRepository returns,
            StockMovementRepository movements,
            ReturnActorResolver actors) {
        this.returns = returns;
        this.movements = movements;
        this.actors = actors;
    }

    @Override
    public void requireTrustedActor(AuthenticatedActor actor) {
        if (actor == null) {
            throw new AccessDeniedException("A trusted return processor is required");
        }

        var user = actors.requireReturnUser();

        if (!Objects.equals(user.getId(), actor.userId())) {
            throw new AccessDeniedException(
                    "The stock movement actor does not match the authenticated user");
        }
    }

    @Override
    public void requireApprovedRestockableReturn(StockChangeCommand command) {
        var context = command.context();

        if (!"SALES_RETURN".equals(context.referenceType())) {
            throw new IllegalArgumentException("Invalid sales return reference type");
        }

        SalesReturn salesReturn = returns.findById(context.referenceId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "The referenced sales return does not exist"));

        if (salesReturn.getStatus() != SalesReturn.ReturnStatus.ACCEPTED) {
            throw new IllegalStateException("Only accepted returns can restore stock");
        }

        if (salesReturn.getProcessedBy() == null
                || !Objects.equals(
                        salesReturn.getProcessedBy().getId(),
                        context.actor().userId())) {
            throw new AccessDeniedException(
                    "The return processor does not match the stock movement actor");
        }

        long persistedQuantity = salesReturn.getItems().stream()
                .filter(item -> Objects.equals(item.getProductId(), command.productId()))
                .mapToLong(SalesReturnItem::getQuantity)
                .sum();

        if (persistedQuantity != command.quantity()) {
            throw new IllegalArgumentException(
                    "Stock restoration quantity does not match the accepted return items");
        }

        boolean alreadyRestored =
                movements.existsByReferenceTypeAndReferenceIdAndProductIdAndMovementType(
                        "SALES_RETURN",
                        salesReturn.getId(),
                        command.productId(),
                        MovementKind.CUSTOMER_RETURN);

        if (alreadyRestored) {
            throw new IllegalStateException(
                    "Stock has already been restored for this return and product");
        }
    }
}

