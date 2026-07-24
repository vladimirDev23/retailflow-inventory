package dev.retailflow.inventory.api;

import dev.retailflow.inventory.application.model.ReservationCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CreateReservationRequest(
        @NotBlank @Size(max = 100) String orderReference,
        @NotNull UUID warehouseId,
        @Positive Long expiresInSeconds,
        @NotEmpty @Size(max = 100) List<@Valid Line> lines) {

    ReservationCommand toCommand() {
        return new ReservationCommand(
                orderReference,
                warehouseId,
                expiresInSeconds,
                lines.stream()
                        .map(line -> new ReservationCommand.Line(
                                line.productId(), line.quantity()))
                        .toList());
    }

    public record Line(@NotNull UUID productId, @Positive long quantity) {}
}

