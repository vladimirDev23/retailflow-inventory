package dev.retailflow.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.retailflow.inventory.application.model.StockAdjustmentCommand;
import dev.retailflow.inventory.application.model.StockAdjustmentType;
import dev.retailflow.inventory.application.model.StockTransferCommand;
import dev.retailflow.inventory.application.model.StockView;
import dev.retailflow.inventory.domain.BusinessRuleViolation;
import dev.retailflow.inventory.domain.Product;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.Warehouse;
import dev.retailflow.inventory.infrastructure.persistence.ProductRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockMovementRepository;
import dev.retailflow.inventory.infrastructure.persistence.WarehouseRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class InventoryServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  private final StockItemRepository stockRepository = mock(StockItemRepository.class);
  private final StockMovementRepository movementRepository = mock(StockMovementRepository.class);
  private final WarehouseRepository warehouseRepository = mock(WarehouseRepository.class);
  private final ProductRepository productRepository = mock(ProductRepository.class);
  private final IdempotentExecutor idempotentExecutor = mock(IdempotentExecutor.class);
  private final OutboxService outboxService = mock(OutboxService.class);
  private final InventoryService service =
      new InventoryService(
          stockRepository,
          movementRepository,
          warehouseRepository,
          productRepository,
          idempotentExecutor,
          outboxService,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void executeIdempotentOperation() {
    doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(4)).get())
        .when(idempotentExecutor)
        .execute(anyString(), anyString(), any(), any(), any());
  }

  @Test
  void receivesStockAndWritesAnAuditMovementAndOutboxEvent() {
    Warehouse warehouse = Warehouse.create("msk-01", "Moscow Centre", NOW);
    Product product = Product.create("rf-coffee", "Coffee", NOW);
    when(warehouseRepository.findById(warehouse.getId())).thenReturn(Optional.of(warehouse));
    when(productRepository.findById(product.getId())).thenReturn(Optional.of(product));
    when(stockRepository.findByWarehouseIdAndProductId(warehouse.getId(), product.getId()))
        .thenReturn(Optional.empty());
    when(stockRepository.saveAndFlush(any(StockItem.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    StockView result =
        service.adjust(
            "receipt-key-001",
            new StockAdjustmentCommand(
                warehouse.getId(), product.getId(), StockAdjustmentType.RECEIPT, 12, "receipt-001"),
            "warehouse-user",
            "corr-001");

    assertThat(result.onHand()).isEqualTo(12);
    assertThat(result.available()).isEqualTo(12);
    assertThat(result.warehouseCode()).isEqualTo("MSK-01");

    ArgumentCaptor<StockMovement> movement = ArgumentCaptor.forClass(StockMovement.class);
    verify(movementRepository).save(movement.capture());
    assertThat(movement.getValue().getOnHandDelta()).isEqualTo(12);
    assertThat(movement.getValue().getActor()).isEqualTo("warehouse-user");
    verify(outboxService)
        .enqueue(
            org.mockito.ArgumentMatchers.eq("StockItem"),
            org.mockito.ArgumentMatchers.eq(result.id()),
            org.mockito.ArgumentMatchers.eq("StockAdjusted"),
            any());
  }

  @Test
  void rejectsTransferToTheSameWarehouseBeforeReadingStock() {
    UUID warehouseId = UUID.randomUUID();

    assertThatThrownBy(
            () ->
                service.transfer(
                    "transfer-key-001",
                    new StockTransferCommand(
                        warehouseId, warehouseId, UUID.randomUUID(), 1, "transfer-001"),
                    "warehouse-user",
                    "corr-002"))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("same_transfer_warehouse");
  }
}
