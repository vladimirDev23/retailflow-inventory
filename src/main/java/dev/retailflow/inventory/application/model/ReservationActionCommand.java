package dev.retailflow.inventory.application.model;

import java.util.UUID;

public record ReservationActionCommand(UUID reservationId, String action) {}

