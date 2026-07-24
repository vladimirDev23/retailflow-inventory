package dev.retailflow.inventory.application;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

class ReservationExpiryWorkerTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Test
  void continuesTheBatchAfterOneReservationFails() {
    ReservationRepository repository = mock(ReservationRepository.class);
    ReservationExpiryService service = mock(ReservationExpiryService.class);
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    when(repository.findDueIds(ReservationStatus.ACTIVE, NOW, PageRequest.of(0, 100)))
        .thenReturn(List.of(first, second));
    doThrow(new IllegalStateException("simulated conflict")).when(service).expire(first, NOW);
    ReservationExpiryWorker worker =
        new ReservationExpiryWorker(repository, service, Clock.fixed(NOW, ZoneOffset.UTC));

    worker.expireDueReservations();

    verify(service).expire(first, NOW);
    verify(service).expire(second, NOW);
  }
}
