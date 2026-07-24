package dev.retailflow.inventory.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.retailflow.inventory.domain.ConflictException;
import dev.retailflow.inventory.domain.IdempotencyRecord;
import dev.retailflow.inventory.infrastructure.persistence.IdempotencyRecordRepository;
import dev.retailflow.inventory.infrastructure.persistence.PostgresAdvisoryLock;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class IdempotentExecutorTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  private final IdempotencyRecordRepository repository = mock(IdempotencyRecordRepository.class);
  private final PostgresAdvisoryLock advisoryLock = mock(PostgresAdvisoryLock.class);
  private final IdempotentExecutor executor =
      new IdempotentExecutor(
          repository,
          advisoryLock,
          new ObjectMapper().findAndRegisterModules(),
          Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void noExistingRecord() {
    when(repository.findByOperationScopeAndIdempotencyKey("stock:adjust", "receipt-key-001"))
        .thenReturn(Optional.empty());
  }

  @Test
  void storesFirstResponseAndReplaysItWithoutCallingOperationAgain() {
    AtomicInteger calls = new AtomicInteger();
    TestResponse first =
        executor.execute(
            "stock:adjust",
            "receipt-key-001",
            Map.of("quantity", 5),
            TestResponse.class,
            () -> new TestResponse("accepted", calls.incrementAndGet()));

    ArgumentCaptor<IdempotencyRecord> record = ArgumentCaptor.forClass(IdempotencyRecord.class);
    verify(repository).save(record.capture());
    when(repository.findByOperationScopeAndIdempotencyKey("stock:adjust", "receipt-key-001"))
        .thenReturn(Optional.of(record.getValue()));

    TestResponse replayed =
        executor.execute(
            "stock:adjust",
            "receipt-key-001",
            Map.of("quantity", 5),
            TestResponse.class,
            () -> new TestResponse("must-not-run", calls.incrementAndGet()));

    assertThat(first).isEqualTo(new TestResponse("accepted", 1));
    assertThat(replayed).isEqualTo(first);
    assertThat(calls).hasValue(1);
    verify(advisoryLock, org.mockito.Mockito.times(2)).acquire("stock:adjust:receipt-key-001");
  }

  @Test
  void rejectsReusedKeyWhenPayloadChanged() {
    executor.execute(
        "stock:adjust",
        "receipt-key-001",
        Map.of("quantity", 5),
        TestResponse.class,
        () -> new TestResponse("accepted", 1));
    ArgumentCaptor<IdempotencyRecord> record = ArgumentCaptor.forClass(IdempotencyRecord.class);
    verify(repository).save(record.capture());
    when(repository.findByOperationScopeAndIdempotencyKey("stock:adjust", "receipt-key-001"))
        .thenReturn(Optional.of(record.getValue()));

    assertThatThrownBy(
            () ->
                executor.execute(
                    "stock:adjust",
                    "receipt-key-001",
                    Map.of("quantity", 6),
                    TestResponse.class,
                    () -> new TestResponse("must-not-run", 2)))
        .isInstanceOf(ConflictException.class)
        .extracting("code")
        .isEqualTo("idempotency_key_reused");
  }

  @Test
  void rejectsUnsafeKeyBeforeAcquiringDatabaseLock() {
    assertThatThrownBy(
            () ->
                executor.execute(
                    "stock:adjust",
                    "bad key",
                    Map.of("quantity", 5),
                    TestResponse.class,
                    () -> new TestResponse("accepted", 1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Idempotency-Key");

    verify(advisoryLock, never()).acquire(org.mockito.ArgumentMatchers.anyString());
  }

  private record TestResponse(String status, int sequence) {}
}
