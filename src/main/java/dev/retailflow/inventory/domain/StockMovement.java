package dev.retailflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock_movements")
public class StockMovement {

    @Id
    private UUID id;

    @Column(name = "stock_item_id", nullable = false)
    private UUID stockItemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StockMovementType type;

    @Column(name = "on_hand_delta", nullable = false)
    private long onHandDelta;

    @Column(name = "reserved_delta", nullable = false)
    private long reservedDelta;

    @Column(name = "reference_id", nullable = false, length = 100)
    private String referenceId;

    @Column(nullable = false, length = 100)
    private String actor;

    @Column(name = "correlation_id", nullable = false, length = 128)
    private String correlationId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StockMovement() {}

    private StockMovement(
            UUID stockItemId,
            StockMovementType type,
            long onHandDelta,
            long reservedDelta,
            String referenceId,
            String actor,
            String correlationId,
            Instant now) {
        this.id = UUID.randomUUID();
        this.stockItemId = stockItemId;
        this.type = type;
        this.onHandDelta = onHandDelta;
        this.reservedDelta = reservedDelta;
        this.referenceId = referenceId;
        this.actor = actor;
        this.correlationId = correlationId;
        this.createdAt = now;
    }

    public static StockMovement record(
            UUID stockItemId,
            StockMovementType type,
            long onHandDelta,
            long reservedDelta,
            String referenceId,
            String actor,
            String correlationId,
            Instant now) {
        return new StockMovement(
                stockItemId,
                type,
                onHandDelta,
                reservedDelta,
                requireText(referenceId, "Reference"),
                requireText(actor, "Actor"),
                requireText(correlationId, "Correlation ID"),
                now);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolation("invalid_movement", field + " must not be blank");
        }
        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public UUID getStockItemId() {
        return stockItemId;
    }

    public StockMovementType getType() {
        return type;
    }

    public long getOnHandDelta() {
        return onHandDelta;
    }

    public long getReservedDelta() {
        return reservedDelta;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getActor() {
        return actor;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

