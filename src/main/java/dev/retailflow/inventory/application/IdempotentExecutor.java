package dev.retailflow.inventory.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.retailflow.inventory.domain.ConflictException;
import dev.retailflow.inventory.domain.IdempotencyRecord;
import dev.retailflow.inventory.infrastructure.persistence.IdempotencyRecordRepository;
import dev.retailflow.inventory.infrastructure.persistence.PostgresAdvisoryLock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class IdempotentExecutor {

    private final IdempotencyRecordRepository repository;
    private final PostgresAdvisoryLock advisoryLock;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public IdempotentExecutor(
            IdempotencyRecordRepository repository,
            PostgresAdvisoryLock advisoryLock,
            ObjectMapper objectMapper,
            Clock clock) {
        this.repository = repository;
        this.advisoryLock = advisoryLock;
        this.objectMapper = objectMapper.copy().enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
        this.clock = clock;
    }

    @Transactional
    public <T> T execute(
            String operationScope,
            String idempotencyKey,
            Object request,
            Class<T> responseType,
            Supplier<T> operation) {
        validateKey(idempotencyKey);
        String requestHash = sha256(serialize(request));
        advisoryLock.acquire(operationScope + ":" + idempotencyKey);

        return repository
                .findByOperationScopeAndIdempotencyKey(operationScope, idempotencyKey)
                .map(record -> replay(record, requestHash, responseType))
                .orElseGet(() -> executeFirst(operationScope, idempotencyKey, requestHash, operation));
    }

    private <T> T executeFirst(
            String operationScope,
            String idempotencyKey,
            String requestHash,
            Supplier<T> operation) {
        T response = operation.get();
        repository.save(
                new IdempotencyRecord(
                        operationScope,
                        idempotencyKey,
                        requestHash,
                        serialize(response),
                        Instant.now(clock)));
        return response;
    }

    private <T> T replay(IdempotencyRecord record, String requestHash, Class<T> responseType) {
        if (!MessageDigest.isEqual(
                record.getRequestHash().getBytes(StandardCharsets.UTF_8),
                requestHash.getBytes(StandardCharsets.UTF_8))) {
            throw new ConflictException(
                    "idempotency_key_reused",
                    "The idempotency key was already used with a different request");
        }
        try {
            return objectMapper.readValue(record.getResponseBody(), responseType);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored idempotency response cannot be read", exception);
        }
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Request cannot be serialized", exception);
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static void validateKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{8,128}")) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must contain 8-128 safe ASCII characters");
        }
    }
}

