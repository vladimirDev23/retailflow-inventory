package dev.retailflow.inventory.application;

import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    prefix = "retailflow.reservations",
    name = "expiry-enabled",
    havingValue = "true",
    matchIfMissing = true)
public class ReservationExpiryWorker {

  private static final Logger LOGGER = LoggerFactory.getLogger(ReservationExpiryWorker.class);

  private final ReservationRepository reservationRepository;
  private final ReservationExpiryService expiryService;
  private final Clock clock;

  public ReservationExpiryWorker(
      ReservationRepository reservationRepository,
      ReservationExpiryService expiryService,
      Clock clock) {
    this.reservationRepository = reservationRepository;
    this.expiryService = expiryService;
    this.clock = clock;
  }

  @Scheduled(fixedDelayString = "${retailflow.reservations.expiry-check-delay:PT30S}")
  public void expireDueReservations() {
    Instant now = Instant.now(clock);
    for (UUID reservationId :
        reservationRepository.findDueIds(ReservationStatus.ACTIVE, now, PageRequest.of(0, 100))) {
      try {
        expiryService.expire(reservationId, now);
      } catch (RuntimeException exception) {
        LOGGER.error("Could not expire reservation {}", reservationId, exception);
      }
    }
  }
}
