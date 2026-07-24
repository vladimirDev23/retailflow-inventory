package dev.retailflow.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.retailflow.inventory.domain.OutboxEvent;
import dev.retailflow.inventory.infrastructure.persistence.OutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Test
  void serializesAndPersistsEventInTheCurrentTransaction() {
    OutboxEventRepository repository = mock(OutboxEventRepository.class);
    OutboxService service =
        new OutboxService(
            repository,
            new ObjectMapper().findAndRegisterModules(),
            Clock.fixed(NOW, ZoneOffset.UTC));
    UUID aggregateId = UUID.randomUUID();

    service.enqueue(
        "StockItem",
        aggregateId,
        "StockAdjusted",
        Map.of("quantity", 5, "referenceId", "receipt-001"));

    ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
    verify(repository).save(event.capture());
    assertThat(event.getValue().getAggregateId()).isEqualTo(aggregateId);
    assertThat(event.getValue().getEventType()).isEqualTo("StockAdjusted");
    assertThat(event.getValue().getPayload())
        .contains("\"quantity\":5")
        .contains("\"referenceId\":\"receipt-001\"");
    assertThat(event.getValue().getOccurredAt()).isEqualTo(NOW);
  }

  @Test
  void reportsSerializationFailureAsInvalidEventPayload() throws Exception {
    OutboxEventRepository repository = mock(OutboxEventRepository.class);
    ObjectMapper objectMapper = mock(ObjectMapper.class);
    when(objectMapper.writeValueAsString(any()))
        .thenThrow(new JsonProcessingException("cannot serialize") {});
    OutboxService service =
        new OutboxService(repository, objectMapper, Clock.fixed(NOW, ZoneOffset.UTC));

    assertThatThrownBy(
            () -> service.enqueue("StockItem", UUID.randomUUID(), "StockAdjusted", new Object()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Outbox payload cannot be serialized");
  }
}
