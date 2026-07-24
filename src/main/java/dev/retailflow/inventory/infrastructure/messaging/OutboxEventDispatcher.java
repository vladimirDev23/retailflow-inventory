package dev.retailflow.inventory.infrastructure.messaging;

import dev.retailflow.inventory.domain.OutboxEvent;
import dev.retailflow.inventory.infrastructure.config.InventoryProperties;
import dev.retailflow.inventory.infrastructure.persistence.OutboxEventRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxEventDispatcher {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(OutboxEventDispatcher.class);
    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(5);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final InventoryProperties properties;
    private final Clock clock;

    public OutboxEventDispatcher(
            OutboxEventRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            InventoryProperties properties,
            Clock clock) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dispatch(UUID eventId) {
        OutboxEvent event = repository.findById(eventId).orElse(null);
        if (event == null || event.getPublishedAt() != null) {
            return;
        }
        try {
            kafkaTemplate
                    .send(
                            properties.outbox().topic(),
                            event.getAggregateId().toString(),
                            event.getPayload())
                    .get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            event.markPublished(Instant.now(clock));
            LOGGER.info(
                    "Published outbox event eventId={} eventType={} aggregateId={}",
                    event.getId(),
                    event.getEventType(),
                    event.getAggregateId());
        } catch (Exception exception) {
            event.markFailed(exception.getMessage());
            LOGGER.warn(
                    "Failed to publish outbox event eventId={} attempts={}",
                    event.getId(),
                    event.getAttempts(),
                    exception);
            if (exception instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
        repository.save(event);
    }
}

