package dev.retailflow.inventory.infrastructure.messaging;

import dev.retailflow.inventory.infrastructure.config.InventoryProperties;
import dev.retailflow.inventory.infrastructure.persistence.OutboxEventRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "retailflow.outbox",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class OutboxPublisher {

    private final OutboxEventRepository repository;
    private final OutboxEventDispatcher dispatcher;
    private final InventoryProperties properties;

    public OutboxPublisher(
            OutboxEventRepository repository,
            OutboxEventDispatcher dispatcher,
            InventoryProperties properties,
            MeterRegistry meterRegistry) {
        this.repository = repository;
        this.dispatcher = dispatcher;
        this.properties = properties;
        Gauge.builder("inventory.outbox.backlog", repository, OutboxEventRepository::countByPublishedAtIsNull)
                .description("Number of inventory events waiting for publication")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${retailflow.outbox.fixed-delay:PT2S}")
    public void publishBatch() {
        repository
                .findByPublishedAtIsNullOrderByOccurredAt(
                        PageRequest.of(0, properties.outbox().batchSize()))
                .stream()
                .map(event -> event.getId())
                .forEach(this::dispatch);
    }

    private void dispatch(UUID eventId) {
        dispatcher.dispatch(eventId);
    }
}

