package dev.retailflow.inventory.infrastructure.persistence;

import dev.retailflow.inventory.domain.OutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    List<OutboxEvent> findByPublishedAtIsNullOrderByOccurredAt(Pageable pageable);

    long countByPublishedAtIsNull();
}
