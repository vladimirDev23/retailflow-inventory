package dev.retailflow.inventory.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    private UUID id;

    @Column(name = "order_reference", nullable = false, length = 100)
    private String orderReference;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ReservationStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "reservation_id", nullable = false)
    @OrderBy("productId ASC")
    private List<ReservationLine> lines = new ArrayList<>();

    protected Reservation() {}

    private Reservation(
            UUID id, String orderReference, UUID warehouseId, Instant expiresAt, Instant now) {
        if (orderReference == null || orderReference.isBlank()) {
            throw new BusinessRuleViolation(
                    "invalid_order_reference", "Order reference must not be blank");
        }
        if (!expiresAt.isAfter(now)) {
            throw new BusinessRuleViolation(
                    "invalid_expiration", "Reservation expiration must be in the future");
        }
        this.id = id;
        this.orderReference = orderReference.trim();
        this.warehouseId = warehouseId;
        this.status = ReservationStatus.ACTIVE;
        this.expiresAt = expiresAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Reservation create(
            String orderReference, UUID warehouseId, Instant expiresAt, Instant now) {
        return new Reservation(UUID.randomUUID(), orderReference, warehouseId, expiresAt, now);
    }

    public void addLine(UUID stockItemId, UUID productId, long quantity) {
        ensureActive();
        if (lines.stream().anyMatch(line -> line.getProductId().equals(productId))) {
            throw new BusinessRuleViolation(
                    "duplicate_product", "A product may appear only once in a reservation");
        }
        lines.add(new ReservationLine(id, stockItemId, productId, quantity));
    }

    public void commit(Instant now) {
        ensureActive();
        if (!expiresAt.isAfter(now)) {
            throw new BusinessRuleViolation(
                    "reservation_expired", "Expired reservation cannot be committed");
        }
        status = ReservationStatus.COMMITTED;
        updatedAt = now;
    }

    public void release(Instant now) {
        ensureActive();
        status = ReservationStatus.RELEASED;
        updatedAt = now;
    }

    public void expire(Instant now) {
        ensureActive();
        if (expiresAt.isAfter(now)) {
            throw new BusinessRuleViolation(
                    "reservation_not_expired", "Reservation has not expired yet");
        }
        status = ReservationStatus.EXPIRED;
        updatedAt = now;
    }

    private void ensureActive() {
        if (status != ReservationStatus.ACTIVE) {
            throw new ConflictException(
                    "reservation_not_active", "Reservation is already " + status.name().toLowerCase());
        }
    }

    public UUID getId() {
        return id;
    }

    public String getOrderReference() {
        return orderReference;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<ReservationLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
