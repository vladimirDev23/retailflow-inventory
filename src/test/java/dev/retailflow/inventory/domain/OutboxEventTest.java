package dev.retailflow.inventory.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventTest {

  @Test
  void tracksPublishAttemptsWithoutPersistingUnboundedErrors() {
    OutboxEvent event =
        new OutboxEvent(
            "Reservation",
            UUID.randomUUID(),
            "StockReserved",
            "{}",
            Instant.parse("2026-01-01T10:00:00Z"));
    String error = "x".repeat(600);

    event.markFailed(error);
    event.markFailed(null);

    assertThat(event.getAttempts()).isEqualTo(2);
    assertThat(event.getLastError()).isEqualTo("Unknown publish error");

    Instant publishedAt = Instant.parse("2026-01-01T10:01:00Z");
    event.markPublished(publishedAt);

    assertThat(event.getPublishedAt()).isEqualTo(publishedAt);
    assertThat(event.getLastError()).isNull();
  }
}
