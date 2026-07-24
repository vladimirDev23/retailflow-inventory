package dev.retailflow.inventory.application.model;

import java.util.UUID;

public record StockTransferCommand(
        UUID sourceWarehouseId,
        UUID destinationWarehouseId,
        UUID productId,
        long quantity,
        String referenceId) {}

