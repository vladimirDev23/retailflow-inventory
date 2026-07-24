package dev.retailflow.inventory.application.model;

import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.StockMovementType;
import java.time.Instant;
import java.util.UUID;

public record StockMovementView(
        UUID id,
        UUID stockItemId,
        StockMovementType type,
        long onHandDelta,
        long reservedDelta,
        String referenceId,
        String actor,
        String correlationId,
        Instant createdAt) {

    public static StockMovementView from(StockMovement movement) {
        return new StockMovementView(
                movement.getId(),
                movement.getStockItemId(),
                movement.getType(),
                movement.getOnHandDelta(),
                movement.getReservedDelta(),
                movement.getReferenceId(),
                movement.getActor(),
                movement.getCorrelationId(),
                movement.getCreatedAt());
    }
}

