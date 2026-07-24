package dev.retailflow.inventory.application;

import dev.retailflow.inventory.application.model.PageResult;
import dev.retailflow.inventory.application.model.StockAdjustmentCommand;
import dev.retailflow.inventory.application.model.StockAdjustmentType;
import dev.retailflow.inventory.application.model.StockMovementView;
import dev.retailflow.inventory.application.model.StockTransferCommand;
import dev.retailflow.inventory.application.model.StockTransferView;
import dev.retailflow.inventory.application.model.StockView;
import dev.retailflow.inventory.domain.BusinessRuleViolation;
import dev.retailflow.inventory.domain.EntityNotFoundException;
import dev.retailflow.inventory.domain.Product;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.StockMovementType;
import dev.retailflow.inventory.domain.Warehouse;
import dev.retailflow.inventory.infrastructure.persistence.ProductRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockMovementRepository;
import dev.retailflow.inventory.infrastructure.persistence.WarehouseRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final StockItemRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final IdempotentExecutor idempotentExecutor;
    private final OutboxService outboxService;
    private final Clock clock;

    public InventoryService(
            StockItemRepository stockRepository,
            StockMovementRepository movementRepository,
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            IdempotentExecutor idempotentExecutor,
            OutboxService outboxService,
            Clock clock) {
        this.stockRepository = stockRepository;
        this.movementRepository = movementRepository;
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.idempotentExecutor = idempotentExecutor;
        this.outboxService = outboxService;
        this.clock = clock;
    }

    public StockView adjust(
            String key, StockAdjustmentCommand command, String actor, String correlationId) {
        return idempotentExecutor.execute(
                "stock:adjust",
                key,
                command,
                StockView.class,
                () -> doAdjust(command, actor, correlationId));
    }

    public StockTransferView transfer(
            String key, StockTransferCommand command, String actor, String correlationId) {
        return idempotentExecutor.execute(
                "stock:transfer",
                key,
                command,
                StockTransferView.class,
                () -> doTransfer(command, actor, correlationId));
    }

    @Transactional(readOnly = true)
    public PageResult<StockView> search(UUID warehouseId, String sku, int page, int size) {
        Page<StockItem> stocks =
                stockRepository.search(
                        warehouseId,
                        normalizeOptional(sku),
                        PageRequest.of(page, size, Sort.by("updatedAt").descending()));
        Map<UUID, Warehouse> warehouses =
                warehouseRepository.findAllById(
                                stocks.getContent().stream()
                                        .map(StockItem::getWarehouseId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        Map<UUID, Product> products =
                productRepository.findAllById(
                                stocks.getContent().stream()
                                        .map(StockItem::getProductId)
                                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(Product::getId, Function.identity()));
        return new PageResult<>(
                stocks.getContent().stream()
                        .map(stock -> StockView.from(
                                stock,
                                warehouses.get(stock.getWarehouseId()),
                                products.get(stock.getProductId())))
                        .toList(),
                stocks.getNumber(),
                stocks.getSize(),
                stocks.getTotalElements(),
                stocks.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PageResult<StockMovementView> movementHistory(
            UUID stockItemId, int page, int size) {
        if (!stockRepository.existsById(stockItemId)) {
            throw new EntityNotFoundException("stock_not_found", "Stock item was not found");
        }
        return PageResult.from(
                movementRepository
                        .findAllByStockItemId(
                                stockItemId,
                                PageRequest.of(page, size, Sort.by("createdAt").descending()))
                        .map(StockMovementView::from));
    }

    private StockView doAdjust(
            StockAdjustmentCommand command, String actor, String correlationId) {
        Warehouse warehouse = requireWarehouse(command.warehouseId());
        Product product = requireProduct(command.productId());
        Instant now = Instant.now(clock);
        StockItem stock =
                stockRepository
                        .findByWarehouseIdAndProductId(command.warehouseId(), command.productId())
                        .orElseGet(() -> StockItem.empty(
                                command.warehouseId(), command.productId(), now));

        StockMovementType movementType;
        long onHandDelta;
        if (command.type() == StockAdjustmentType.RECEIPT) {
            stock.receive(command.quantity(), now);
            movementType = StockMovementType.RECEIPT;
            onHandDelta = command.quantity();
        } else if (command.type() == StockAdjustmentType.WRITE_OFF) {
            stock.writeOff(command.quantity(), now);
            movementType = StockMovementType.WRITE_OFF;
            onHandDelta = -command.quantity();
        } else {
            throw new BusinessRuleViolation(
                    "invalid_adjustment_type", "Adjustment type is required");
        }

        stockRepository.saveAndFlush(stock);
        movementRepository.save(
                StockMovement.record(
                        stock.getId(),
                        movementType,
                        onHandDelta,
                        0,
                        command.referenceId(),
                        actor,
                        correlationId,
                        now));
        outboxService.enqueue(
                "StockItem",
                stock.getId(),
                "StockAdjusted",
                eventPayload(stock, movementType.name(), command.referenceId(), now));
        return StockView.from(stock, warehouse, product);
    }

    private StockTransferView doTransfer(
            StockTransferCommand command, String actor, String correlationId) {
        if (command.sourceWarehouseId().equals(command.destinationWarehouseId())) {
            throw new BusinessRuleViolation(
                    "same_transfer_warehouse",
                    "Source and destination warehouses must be different");
        }
        Warehouse sourceWarehouse = requireWarehouse(command.sourceWarehouseId());
        Warehouse destinationWarehouse = requireWarehouse(command.destinationWarehouseId());
        Product product = requireProduct(command.productId());
        Instant now = Instant.now(clock);

        StockItem source =
                stockRepository
                        .findByWarehouseIdAndProductId(
                                command.sourceWarehouseId(), command.productId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "source_stock_not_found", "Source stock item was not found"));
        StockItem destination =
                stockRepository
                        .findByWarehouseIdAndProductId(
                                command.destinationWarehouseId(), command.productId())
                        .orElseGet(() -> StockItem.empty(
                                command.destinationWarehouseId(), command.productId(), now));

        source.writeOff(command.quantity(), now);
        destination.receive(command.quantity(), now);
        stockRepository.saveAllAndFlush(java.util.List.of(source, destination));
        movementRepository.saveAll(
                java.util.List.of(
                        StockMovement.record(
                                source.getId(),
                                StockMovementType.TRANSFER_OUT,
                                -command.quantity(),
                                0,
                                command.referenceId(),
                                actor,
                                correlationId,
                                now),
                        StockMovement.record(
                                destination.getId(),
                                StockMovementType.TRANSFER_IN,
                                command.quantity(),
                                0,
                                command.referenceId(),
                                actor,
                                correlationId,
                                now)));
        outboxService.enqueue(
                "StockTransfer",
                source.getId(),
                "StockTransferred",
                Map.of(
                        "sourceStockItemId", source.getId(),
                        "destinationStockItemId", destination.getId(),
                        "productId", product.getId(),
                        "quantity", command.quantity(),
                        "referenceId", command.referenceId(),
                        "occurredAt", now));
        return new StockTransferView(
                StockView.from(source, sourceWarehouse, product),
                StockView.from(destination, destinationWarehouse, product));
    }

    private Warehouse requireWarehouse(UUID id) {
        return warehouseRepository
                .findById(id)
                .filter(Warehouse::isActive)
                .orElseThrow(() -> new EntityNotFoundException(
                        "warehouse_not_found", "Active warehouse was not found"));
    }

    private Product requireProduct(UUID id) {
        return productRepository
                .findById(id)
                .filter(Product::isActive)
                .orElseThrow(() -> new EntityNotFoundException(
                        "product_not_found", "Active product was not found"));
    }

    private static Map<String, Object> eventPayload(
            StockItem stock, String reason, String referenceId, Instant occurredAt) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("stockItemId", stock.getId());
        payload.put("warehouseId", stock.getWarehouseId());
        payload.put("productId", stock.getProductId());
        payload.put("onHand", stock.getOnHand());
        payload.put("reserved", stock.getReserved());
        payload.put("available", stock.available());
        payload.put("reason", reason);
        payload.put("referenceId", referenceId);
        payload.put("occurredAt", occurredAt);
        return payload;
    }

    private static String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

