package dev.retailflow.inventory.application.model;

import dev.retailflow.inventory.domain.Reservation;
import dev.retailflow.inventory.domain.ReservationLine;
import dev.retailflow.inventory.domain.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReservationView(
        UUID id,
        String orderReference,
        UUID warehouseId,
        ReservationStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt,
        List<Line> lines) {

    public static ReservationView from(Reservation reservation) {
        return new ReservationView(
                reservation.getId(),
                reservation.getOrderReference(),
                reservation.getWarehouseId(),
                reservation.getStatus(),
                reservation.getExpiresAt(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt(),
                reservation.getLines().stream().map(Line::from).toList());
    }

    public record Line(UUID productId, long quantity) {

        static Line from(ReservationLine line) {
            return new Line(line.getProductId(), line.getQuantity());
        }
    }
}

