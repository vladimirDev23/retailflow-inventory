package dev.retailflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "stock_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_stock_warehouse_product",
                columnNames = {"warehouse_id", "product_id"}))
public class StockItem {

    @Id
    private UUID id;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "on_hand", nullable = false)
    private long onHand;

    @Column(nullable = false)
    private long reserved;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StockItem() {}

    private StockItem(UUID id, UUID warehouseId, UUID productId, Instant now) {
        this.id = id;
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.onHand = 0;
        this.reserved = 0;
        this.updatedAt = now;
    }

    public static StockItem empty(UUID warehouseId, UUID productId, Instant now) {
        return new StockItem(UUID.randomUUID(), warehouseId, productId, now);
    }

    public void receive(long quantity, Instant now) {
        requirePositive(quantity);
        onHand = Math.addExact(onHand, quantity);
        updatedAt = now;
    }

    public void writeOff(long quantity, Instant now) {
        requirePositive(quantity);
        if (available() < quantity) {
            throw insufficient(quantity);
        }
        onHand -= quantity;
        updatedAt = now;
    }

    public void reserve(long quantity, Instant now) {
        requirePositive(quantity);
        if (available() < quantity) {
            throw insufficient(quantity);
        }
        reserved = Math.addExact(reserved, quantity);
        updatedAt = now;
    }

    public void release(long quantity, Instant now) {
        requirePositive(quantity);
        if (reserved < quantity) {
            throw new BusinessRuleViolation(
                    "invalid_reservation_quantity", "Cannot release more than reserved");
        }
        reserved -= quantity;
        updatedAt = now;
    }

    public void commit(long quantity, Instant now) {
        requirePositive(quantity);
        if (reserved < quantity || onHand < quantity) {
            throw new BusinessRuleViolation(
                    "invalid_reservation_quantity", "Cannot commit quantity that is not reserved");
        }
        reserved -= quantity;
        onHand -= quantity;
        updatedAt = now;
    }

    public long available() {
        return onHand - reserved;
    }

    private BusinessRuleViolation insufficient(long requested) {
        return new BusinessRuleViolation(
                "insufficient_stock",
                "Requested " + requested + " units but only " + available() + " are available");
    }

    private static void requirePositive(long quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleViolation("invalid_quantity", "Quantity must be positive");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getProductId() {
        return productId;
    }

    public long getOnHand() {
        return onHand;
    }

    public long getReserved() {
        return reserved;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

