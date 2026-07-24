# Resume Notes

This file separates evidence already verified from topics that must be learned or
validated before presenting them in an interview.

## VERIFIED CLAIMS

- Designed and implemented a Java 21 / Spring Boot 4 inventory service with versioned
  REST contracts for warehouses, products, stock adjustments, transfers, and
  reservations.
- Modelled stock invariants in the domain and PostgreSQL constraints so reserved and
  on-hand quantities cannot become negative or contradictory.
- Implemented persistent idempotency using canonical request hashes, PostgreSQL advisory
  locks, and replayable responses.
- Added optimistic entity versioning and deterministic reservation-line ordering for
  concurrent stock writes.
- Implemented an immutable movement ledger with actor, reference, and correlation data.
- Implemented a PostgreSQL transactional outbox and a retrying Kafka publisher.
- Added Flyway migrations, JWT role authorization, Actuator health probes, Prometheus
  metrics, structured logs, Docker/Compose definitions, and a runnable smoke scenario.
- Added unit and ArchUnit coverage for domain invariants, idempotency, stock workflows,
  outbox serialization, JWT claims, and layer boundaries.
- Locally verified on Java 21: clean compile/package, 22 passing unit/architecture tests,
  0 Checkstyle violations, Spotless, a 40% JaCoCo line-coverage gate, and 44.3% measured
  line coverage without integration tests.
- Patched the dependency set after an OWASP scan and verified no unsuppressed CVSS 7+
  finding; documented the one producer-only Kafka advisory as a time-bounded suppression.
- Added PostgreSQL Testcontainers scenarios for migration, end-to-end inventory flow,
  idempotent replay, and concurrent reservation of the last units; their source compiles
  locally.
- Added GitHub Actions definitions for full Testcontainers verification, Compose smoke
  testing, secret-history scanning, dependency scanning, and dependency updates.

## LEARNING REQUIRED

- Execute and debug the Testcontainers tests on a real Docker runtime before claiming
  they pass.
- Execute the complete Compose smoke path and inspect the built image before claiming
  container verification.
- Observe a real Kafka event and failure/recovery cycle before claiming the publisher was
  runtime-tested.
- Confirm the first GitHub Actions runs before claiming CI is green.
- Be able to explain why the idempotency advisory lock and stock optimistic lock solve
  different races.
- Be able to explain at-least-once outbox delivery, consumer deduplication, and why this
  is not exactly-once end to end.
- Be able to discuss when optimistic locking becomes inefficient and which measurements
  would justify another strategy.
- Understand the limitations of in-memory users and HS256 compared with external OIDC,
  JWKS rotation, and asymmetric signing.
- Practice the failure modes in `docs/runbook.md`, especially Kafka outage, migration
  failure, and overdue reservations.
