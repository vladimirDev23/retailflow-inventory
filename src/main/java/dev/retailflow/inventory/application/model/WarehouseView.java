package dev.retailflow.inventory.application.model;

import dev.retailflow.inventory.domain.Warehouse;
import java.time.Instant;
import java.util.UUID;

public record WarehouseView(
        UUID id, String code, String name, boolean active, Instant createdAt) {

    public static WarehouseView from(Warehouse warehouse) {
        return new WarehouseView(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.isActive(),
                warehouse.getCreatedAt());
    }
}

