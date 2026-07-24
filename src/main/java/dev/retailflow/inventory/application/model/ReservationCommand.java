package dev.retailflow.inventory.application.model;

import java.util.List;
import java.util.UUID;

public record ReservationCommand(
        String orderReference,
        UUID warehouseId,
        Long expiresInSeconds,
        List<Line> lines) {

    public record Line(UUID productId, long quantity) {}
}

