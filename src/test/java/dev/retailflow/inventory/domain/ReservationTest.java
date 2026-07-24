package dev.retailflow.inventory.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReservationTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Test
  void commitsActiveReservationBeforeExpiry() {
    Reservation reservation =
        Reservation.create("order-100", UUID.randomUUID(), NOW.plusSeconds(300), NOW);
    reservation.addLine(UUID.randomUUID(), UUID.randomUUID(), 2);

    reservation.commit(NOW.plusSeconds(60));

    assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.COMMITTED);
    assertThat(reservation.getLines()).hasSize(1);
    assertThat(reservation.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
  }

  @Test
  void blocksDuplicateProductsAndMutationAfterCompletion() {
    Reservation reservation =
        Reservation.create("order-101", UUID.randomUUID(), NOW.plusSeconds(300), NOW);
    UUID productId = UUID.randomUUID();
    reservation.addLine(UUID.randomUUID(), productId, 1);

    assertThatThrownBy(() -> reservation.addLine(UUID.randomUUID(), productId, 1))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("duplicate_product");

    reservation.release(NOW.plusSeconds(10));

    assertThatThrownBy(() -> reservation.commit(NOW.plusSeconds(20)))
        .isInstanceOf(ConflictException.class)
        .extracting("code")
        .isEqualTo("reservation_not_active");
  }

  @Test
  void requiresExpiryBeforeExpiringAndForbidsLateCommit() {
    Reservation reservation =
        Reservation.create("order-102", UUID.randomUUID(), NOW.plusSeconds(30), NOW);

    assertThatThrownBy(() -> reservation.expire(NOW.plusSeconds(29)))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("reservation_not_expired");
    assertThatThrownBy(() -> reservation.commit(NOW.plusSeconds(30)))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("reservation_expired");

    reservation.expire(NOW.plusSeconds(30));
    assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
  }

  @Test
  void rejectsBlankReferencesAndPastExpiration() {
    UUID warehouseId = UUID.randomUUID();

    assertThatThrownBy(() -> Reservation.create(" ", warehouseId, NOW.plusSeconds(10), NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("invalid_order_reference");
    assertThatThrownBy(() -> Reservation.create("order-103", warehouseId, NOW, NOW))
        .isInstanceOf(BusinessRuleViolation.class)
        .extracting("code")
        .isEqualTo("invalid_expiration");
  }
}
