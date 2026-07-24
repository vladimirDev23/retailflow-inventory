package dev.retailflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.retailflow.inventory.application.CatalogService;
import dev.retailflow.inventory.application.InventoryService;
import dev.retailflow.inventory.application.ReservationService;
import dev.retailflow.inventory.application.model.ProductView;
import dev.retailflow.inventory.application.model.ReservationCommand;
import dev.retailflow.inventory.application.model.ReservationView;
import dev.retailflow.inventory.application.model.StockAdjustmentCommand;
import dev.retailflow.inventory.application.model.StockAdjustmentType;
import dev.retailflow.inventory.application.model.WarehouseView;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ReservationConcurrencyIT extends PostgresIntegrationTest {

  @Autowired CatalogService catalogService;
  @Autowired InventoryService inventoryService;
  @Autowired ReservationService reservationService;
  @Autowired ReservationRepository reservationRepository;
  @Autowired StockItemRepository stockItemRepository;
  @Autowired JdbcTemplate jdbcTemplate;

  @BeforeEach
  void cleanDatabase() {
    jdbcTemplate.execute(
        """
                truncate table
                    reservation_lines,
                    reservations,
                    stock_movements,
                    stock_items,
                    outbox_events,
                    idempotency_records,
                    products,
                    warehouses
                cascade
                """);
  }

  @Test
  void allowsOnlyOneConcurrentReservationForTheLastAvailableUnits() throws Exception {
    WarehouseView warehouse =
        catalogService.createWarehouse(
            "warehouse-concurrency-01", "msk-02", "Moscow Overflow Centre");
    ProductView product =
        catalogService.createProduct("product-concurrency-001", "rf-tea-500g", "Tea 500 g");
    inventoryService.adjust(
        "receipt-concurrency-001",
        new StockAdjustmentCommand(
            warehouse.id(), product.id(), StockAdjustmentType.RECEIPT, 5, "receipt-concurrency"),
        "integration-test",
        "corr-concurrency-setup");

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Object> first =
          executor.submit(
              () ->
                  reserveAtTheSameTime(
                      ready,
                      start,
                      warehouse,
                      product,
                      "reservation-concurrency-01",
                      "order-concurrency-01"));
      Future<Object> second =
          executor.submit(
              () ->
                  reserveAtTheSameTime(
                      ready,
                      start,
                      warehouse,
                      product,
                      "reservation-concurrency-02",
                      "order-concurrency-02"));

      ready.await();
      start.countDown();
      List<Object> results = List.of(first.get(), second.get());

      assertThat(results).filteredOn(ReservationView.class::isInstance).hasSize(1);
      assertThat(results).filteredOn(Throwable.class::isInstance).hasSize(1);
    }

    assertThat(reservationRepository.count()).isEqualTo(1);
    assertThat(stockItemRepository.findByWarehouseIdAndProductId(warehouse.id(), product.id()))
        .hasValueSatisfying(
            stock -> {
              assertThat(stock.getOnHand()).isEqualTo(5);
              assertThat(stock.getReserved()).isEqualTo(5);
              assertThat(stock.available()).isZero();
            });
  }

  private Object reserveAtTheSameTime(
      CountDownLatch ready,
      CountDownLatch start,
      WarehouseView warehouse,
      ProductView product,
      String idempotencyKey,
      String orderReference) {
    ready.countDown();
    try {
      start.await();
      return reservationService.create(
          idempotencyKey,
          new ReservationCommand(
              orderReference,
              warehouse.id(),
              300L,
              List.of(new ReservationCommand.Line(product.id(), 5))),
          "integration-test",
          "corr-" + orderReference);
    } catch (Throwable failure) {
      return failure;
    }
  }
}
