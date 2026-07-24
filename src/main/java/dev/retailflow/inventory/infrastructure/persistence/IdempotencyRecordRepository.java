package dev.retailflow.inventory.infrastructure.persistence;

import dev.retailflow.inventory.domain.IdempotencyRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByOperationScopeAndIdempotencyKey(
            String operationScope, String idempotencyKey);
}

