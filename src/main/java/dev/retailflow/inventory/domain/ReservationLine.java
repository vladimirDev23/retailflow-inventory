package dev.retailflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "reservation_lines")
public class ReservationLine {

    @Id
    private UUID id;

    @Column(name = "reservation_id", nullable = false, insertable = false, updatable = false)
    private UUID reservationId;

    @Column(name = "stock_item_id", nullable = false)
    private UUID stockItemId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(nullable = false)
    private long quantity;

    protected ReservationLine() {}

    ReservationLine(UUID reservationId, UUID stockItemId, UUID productId, long quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleViolation("invalid_quantity", "Quantity must be positive");
        }
        this.id = UUID.randomUUID();
        this.reservationId = reservationId;
        this.stockItemId = stockItemId;
        this.productId = productId;
        this.quantity = quantity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getReservationId() {
        return reservationId;
    }

    public UUID getStockItemId() {
        return stockItemId;
    }

    public UUID getProductId() {
        return productId;
    }

    public long getQuantity() {
        return quantity;
    }
}
