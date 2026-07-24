package dev.retailflow.inventory.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockItemTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Test
  void preservesStockInvariantsAcrossReservationLifecycle() {
    StockItem stock = StockItem.empty(UUID.randomUUID(), UUID.randomUUID(), NOW);

    stock.receive(10, NOW);
    stock.reserve(4, NOW.plusSeconds(1));

    assertThat(stock.getOnHand()).isEqualTo(10);
    assertThat(stock.getReserved()).isEqualTo(4);
    assertThat(stock.available()).isEqualTo(6);

    stock.commit(3, NOW.plusSeconds(2));
    stock.release(1, NOW.plusSeconds(3));

    assertThat(stock.getOnHand()).isEqualTo(7);
    assertThat(stock.getReserved()).isZero();
    assertThat(stock.available()).isEqualTo(7);
  }

  @Test
  void preventsOversellingAndWritingOffReservedStock() {
    StockItem stock = StockItem.empty(UUID.randomUUID(), UUID.randomUUID(), NOW);
    stock.receive(5, NOW);
    stock.reserve(4, NOW);

    assertThatThrownBy(() -> stock.reserve(2, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("insufficient_stock");
    assertThatThrownBy(() -> stock.writeOff(2, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("insufficient_stock");
  }

  @Test
  void rejectsNonPositiveAndUnreservedQuantities() {
    StockItem stock = StockItem.empty(UUID.randomUUID(), UUID.randomUUID(), NOW);

    assertThatThrownBy(() -> stock.receive(0, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .hasMessage("Quantity must be positive");
    assertThatThrownBy(() -> stock.release(1, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .hasMessage("Cannot release more than reserved");
    assertThatThrownBy(() -> stock.commit(1, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .hasMessage("Cannot commit quantity that is not reserved");
  }
}
