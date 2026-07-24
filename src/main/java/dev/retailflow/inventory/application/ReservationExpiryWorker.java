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
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(
        prefix = "retailflow.reservations",
        name = "expiry-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class ReservationExpiryWorker {

    private static final String SYSTEM_ACTOR = "reservation-expiry-worker";

    private final ReservationRepository reservationRepository;
    private final StockItemRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final OutboxService outboxService;
    private final Clock clock;

    public ReservationExpiryWorker(
            ReservationRepository reservationRepository,
            StockItemRepository stockRepository,
            StockMovementRepository movementRepository,
            OutboxService outboxService,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.stockRepository = stockRepository;
        this.movementRepository = movementRepository;
        this.outboxService = outboxService;
        this.clock = clock;
    }

    @Scheduled(
            fixedDelayString =
                    "${retailflow.reservations.expiry-check-delay:PT30S}")
    @Transactional
    public void expireDueReservations() {
        Instant now = Instant.now(clock);
        for (Reservation reservation :
                reservationRepository
                        .findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAt(
                                ReservationStatus.ACTIVE, now)) {
            expire(reservation, now);
        }
    }

    private void expire(Reservation reservation, Instant now) {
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

