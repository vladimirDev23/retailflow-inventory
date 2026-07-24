package dev.retailflow.inventory.api;

import dev.retailflow.inventory.application.model.StockAdjustmentCommand;
import dev.retailflow.inventory.application.model.StockAdjustmentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record StockAdjustmentRequest(
        @NotNull UUID warehouseId,
        @NotNull UUID productId,
        @NotNull StockAdjustmentType type,
        @Positive long quantity,
        @NotBlank @Size(max = 100) String referenceId) {

    StockAdjustmentCommand toCommand() {
        return new StockAdjustmentCommand(
                warehouseId, productId, type, quantity, referenceId);
    }
}

