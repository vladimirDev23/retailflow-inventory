package dev.retailflow.inventory.application.model;

import java.util.UUID;

public record StockAdjustmentCommand(
        UUID warehouseId,
        UUID productId,
        StockAdjustmentType type,
        long quantity,
        String referenceId) {}

