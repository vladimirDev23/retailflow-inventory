package dev.retailflow.inventory.application.model;

import dev.retailflow.inventory.domain.Product;
import java.time.Instant;
import java.util.UUID;

public record ProductView(UUID id, String sku, String name, boolean active, Instant createdAt) {

    public static ProductView from(Product product) {
        return new ProductView(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.isActive(),
                product.getCreatedAt());
    }
}

