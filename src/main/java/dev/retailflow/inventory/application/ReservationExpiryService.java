package dev.retailflow.inventory.application;

import dev.retailflow.inventory.application.model.ReservationView;
import dev.retailflow.inventory.domain.Reservation;
import dev.retailflow.inventory.domain.ReservationLine;
import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.StockMovementType;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockMovementRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationExpiryService {

  private static final String SYSTEM_ACTOR = "reservation-expiry-worker";

  private final ReservationRepository reservationRepository;
  private final StockItemRepository stockRepository;
  private final StockMovementRepository movementRepository;
  private final OutboxService outboxService;

  public ReservationExpiryService(
      ReservationRepository reservationRepository,
      StockItemRepository stockRepository,
      StockMovementRepository movementRepository,
      OutboxService outboxService) {
    this.reservationRepository = reservationRepository;
    this.stockRepository = stockRepository;
    this.movementRepository = movementRepository;
    this.outboxService = outboxService;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void expire(UUID reservationId, Instant now) {
    Reservation reservation = reservationRepository.findById(reservationId).orElse(null);
    if (reservation == null
        || reservation.getStatus() != ReservationStatus.ACTIVE
        || reservation.getExpiresAt().isAfter(now)) {
      return;
    }

    Map<UUID, StockItem> stocks =
        stockRepository
            .findAllById(
                reservation.getLines().stream()
                    .map(ReservationLine::getStockItemId)
                    .collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(StockItem::getId, Function.identity()));
    String correlationId = "expiry-" + reservation.getId();
    for (ReservationLine line : reservation.getLines()) {
      StockItem stock = stocks.get(line.getStockItemId());
      if (stock == null) {
        throw new IllegalStateException("Reservation references a missing stock item");
      }
      stock.release(line.getQuantity(), now);
      movementRepository.save(
          StockMovement.record(
              stock.getId(),
              StockMovementType.RELEASED,
              0,
              -line.getQuantity(),
              reservation.getId().toString(),
              SYSTEM_ACTOR,
              correlationId,
              now));
    }

    reservation.expire(now);
    stockRepository.saveAll(stocks.values());
    reservationRepository.save(reservation);
    ReservationView view = ReservationView.from(reservation);
    outboxService.enqueue(
        "Reservation",
        reservation.getId(),
        "ReservationExpired",
        Map.of(
            "reservationId", view.id(),
            "orderReference", view.orderReference(),
            "warehouseId", view.warehouseId(),
            "status", view.status(),
            "occurredAt", now));
  }
}
