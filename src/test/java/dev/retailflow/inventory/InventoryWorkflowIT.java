package dev.retailflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.retailflow.inventory.application.CatalogService;
import dev.retailflow.inventory.application.InventoryService;
import dev.retailflow.inventory.application.ReservationService;
import dev.retailflow.inventory.application.model.ProductView;
import dev.retailflow.inventory.application.model.ReservationCommand;
import dev.retailflow.inventory.application.model.ReservationView;
import dev.retailflow.inventory.application.model.StockAdjustmentCommand;
import dev.retailflow.inventory.application.model.StockAdjustmentType;
import dev.retailflow.inventory.application.model.StockView;
import dev.retailflow.inventory.application.model.WarehouseView;
import dev.retailflow.inventory.domain.ConflictException;
import dev.retailflow.inventory.domain.ReservationStatus;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class InventoryWorkflowIT extends PostgresIntegrationTest {

  @Autowired CatalogService catalogService;
  @Autowired InventoryService inventoryService;
  @Autowired ReservationService reservationService;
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
  void appliesMigrationsAndCompletesAnIdempotentReservationWorkflow() {
    Integer migrationCount =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where success", Integer.class);
    assertThat(migrationCount).isPositive();

    WarehouseView warehouse =
        catalogService.createWarehouse(
            "warehouse-create-001", "msk-01", "Moscow Distribution Centre");
    WarehouseView replayedWarehouse =
        catalogService.createWarehouse(
            "warehouse-create-001", "msk-01", "Moscow Distribution Centre");
    assertThat(replayedWarehouse).isEqualTo(warehouse);
    assertThatThrownBy(
            () ->
                catalogService.createWarehouse(
                    "warehouse-create-001", "spb-01", "Saint Petersburg Centre"))
        .isInstanceOf(ConflictException.class)
        .extracting("code")
        .isEqualTo("idempotency_key_reused");

    ProductView product =
        catalogService.createProduct("product-create-0001", "rf-coffee-1kg", "Coffee Beans 1 kg");
    StockView stock =
        inventoryService.adjust(
            "stock-receipt-0001",
            new StockAdjustmentCommand(
                warehouse.id(), product.id(), StockAdjustmentType.RECEIPT, 25, "receipt-2026-001"),
            "integration-test",
            "corr-integration-001");

    assertThat(stock.available()).isEqualTo(25);

    ReservationCommand command =
        new ReservationCommand(
            "order-2026-001",
            warehouse.id(),
            300L,
            List.of(new ReservationCommand.Line(product.id(), 4)));
    ReservationView reservation =
        reservationService.create(
            "reservation-create-001", command, "integration-test", "corr-integration-002");
    ReservationView replayedReservation =
        reservationService.create(
            "reservation-create-001", command, "integration-test", "corr-integration-002");

    assertThat(replayedReservation).isEqualTo(reservation);
    assertThat(reservation.status()).isEqualTo(ReservationStatus.ACTIVE);

    ReservationView committed =
        reservationService.commit(
            reservation.id(), "reservation-commit-001", "integration-test", "corr-integration-003");

    assertThat(committed.status()).isEqualTo(ReservationStatus.COMMITTED);
    assertThat(inventoryService.search(warehouse.id(), product.sku(), 0, 10).items())
        .singleElement()
        .satisfies(
            current -> {
              assertThat(current.onHand()).isEqualTo(21);
              assertThat(current.reserved()).isZero();
              assertThat(current.available()).isEqualTo(21);
            });
  }
}
