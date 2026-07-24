package dev.retailflow.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.retailflow.inventory.domain.Reservation;
import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.StockMovementType;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockMovementRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReservationExpiryServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
  private final StockItemRepository stockRepository = mock(StockItemRepository.class);
  private final StockMovementRepository movementRepository = mock(StockMovementRepository.class);
  private final OutboxService outboxService = mock(OutboxService.class);
  private final ReservationExpiryService service =
      new ReservationExpiryService(
          reservationRepository, stockRepository, movementRepository, outboxService);

  @Test
  void expiresOneReservationAndReleasesItsStockAtomically() {
    UUID warehouseId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();
    StockItem stock = StockItem.empty(warehouseId, productId, NOW.minus(2, ChronoUnit.HOURS));
    stock.receive(10, NOW.minus(2, ChronoUnit.HOURS));
    stock.reserve(3, NOW.minus(1, ChronoUnit.HOURS));
    Reservation reservation =
        Reservation.create("order-001", warehouseId, NOW, NOW.minus(2, ChronoUnit.HOURS));
    reservation.addLine(stock.getId(), productId, 3);
    when(reservationRepository.findById(reservation.getId())).thenReturn(Optional.of(reservation));
    when(stockRepository.findAllById(any())).thenReturn(List.of(stock));

    service.expire(reservation.getId(), NOW);

    assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
    assertThat(stock.getReserved()).isZero();
    ArgumentCaptor<StockMovement> movement = ArgumentCaptor.forClass(StockMovement.class);
    verify(movementRepository).save(movement.capture());
    assertThat(movement.getValue().getType()).isEqualTo(StockMovementType.RELEASED);
    assertThat(movement.getValue().getReservedDelta()).isEqualTo(-3);
    verify(outboxService)
        .enqueue(
            org.mockito.ArgumentMatchers.eq("Reservation"),
            org.mockito.ArgumentMatchers.eq(reservation.getId()),
            org.mockito.ArgumentMatchers.eq("ReservationExpired"),
            any());
  }

  @Test
  void ignoresAReservationThatWasAlreadyHandled() {
    Reservation reservation =
        Reservation.create("order-002", UUID.randomUUID(), NOW, NOW.minus(2, ChronoUnit.HOURS));
    reservation.release(NOW.minus(1, ChronoUnit.HOURS));
    when(reservationRepository.findById(reservation.getId())).thenReturn(Optional.of(reservation));

    service.expire(reservation.getId(), NOW);

    verify(stockRepository, never()).findAllById(any());
    verify(outboxService, never()).enqueue(any(), any(), any(), any());
  }
}
