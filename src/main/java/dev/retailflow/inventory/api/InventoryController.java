package dev.retailflow.inventory.api;

import dev.retailflow.inventory.application.InventoryService;
import dev.retailflow.inventory.application.model.PageResult;
import dev.retailflow.inventory.application.model.StockMovementView;
import dev.retailflow.inventory.application.model.StockTransferView;
import dev.retailflow.inventory.application.model.StockView;
import dev.retailflow.inventory.infrastructure.web.CorrelationIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/stocks")
public class InventoryController {

    private final InventoryService service;

    public InventoryController(InventoryService service) {
        this.service = service;
    }

    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public StockView adjust(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{8,128}")
                    String key,
            @Valid @RequestBody StockAdjustmentRequest request,
            Authentication authentication) {
        return service.adjust(
                key,
                request.toCommand(),
                authentication.getName(),
                CorrelationIdFilter.current());
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER')")
    public StockTransferView transfer(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{8,128}")
                    String key,
            @Valid @RequestBody StockTransferRequest request,
            Authentication authentication) {
        return service.transfer(
                key,
                request.toCommand(),
                authentication.getName(),
                CorrelationIdFilter.current());
    }

    @GetMapping
    public PageResult<StockView> search(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) String sku,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.search(warehouseId, sku, page, size);
    }

    @GetMapping("/{stockItemId}/movements")
    public PageResult<StockMovementView> movementHistory(
            @PathVariable UUID stockItemId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.movementHistory(stockItemId, page, size);
    }
}

