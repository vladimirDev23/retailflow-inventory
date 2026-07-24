package dev.retailflow.inventory.application.model;

import dev.retailflow.inventory.domain.Product;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.Warehouse;
import java.time.Instant;
import java.util.UUID;

public record StockView(
        UUID id,
        UUID warehouseId,
        String warehouseCode,
        UUID productId,
        String sku,
        String productName,
        long onHand,
        long reserved,
        long available,
        long version,
        Instant updatedAt) {

    public static StockView from(StockItem stock, Warehouse warehouse, Product product) {
        return new StockView(
                stock.getId(),
                stock.getWarehouseId(),
                warehouse.getCode(),
                stock.getProductId(),
                product.getSku(),
                product.getName(),
                stock.getOnHand(),
                stock.getReserved(),
                stock.available(),
                stock.getVersion(),
                stock.getUpdatedAt());
    }
}

