package dev.retailflow.inventory.api;

import dev.retailflow.inventory.application.model.StockTransferCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record StockTransferRequest(
        @NotNull UUID sourceWarehouseId,
        @NotNull UUID destinationWarehouseId,
        @NotNull UUID productId,
        @Positive long quantity,
        @NotBlank @Size(max = 100) String referenceId) {

    StockTransferCommand toCommand() {
        return new StockTransferCommand(
                sourceWarehouseId,
                destinationWarehouseId,
                productId,
                quantity,
                referenceId);
    }
}

