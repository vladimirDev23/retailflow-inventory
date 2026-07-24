# RetailFlow Inventory

[![CI](https://github.com/vladimirDev23/retailflow-inventory/actions/workflows/ci.yml/badge.svg)](https://github.com/vladimirDev23/retailflow-inventory/actions/workflows/ci.yml)
[![Security](https://github.com/vladimirDev23/retailflow-inventory/actions/workflows/security.yml/badge.svg)](https://github.com/vladimirDev23/retailflow-inventory/actions/workflows/security.yml)
[![Java 21](https://img.shields.io/badge/Java-21-ED8B00.svg)](https://adoptium.net/)
[![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F.svg)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

RetailFlow Inventory is a production-minded service for warehouse stock, transfers, and
order reservations. It focuses on the difficult parts of inventory systems: preventing
overselling, making retries safe, preserving an audit trail, and publishing reliable
domain events.

This is the Java service in the broader RetailFlow portfolio architecture. It owns stock
as the single source of truth and exposes a versioned REST API for warehouse operators
and order-processing clients.

## What it demonstrates

| Capability | Implementation |
| --- | --- |
| Stock integrity | Domain invariants plus PostgreSQL constraints |
| Concurrent updates | JPA optimistic locking with `@Version` |
| Safe client retries | Persistent idempotency responses protected by PostgreSQL advisory locks |
| Reservation lifecycle | `ACTIVE → COMMITTED`, `RELEASED`, or `EXPIRED` |
| Auditability | Immutable stock-movement ledger with actor and correlation ID |
| Reliable events | Transactional outbox published to Kafka after database commit |
| API security | Stateless HS256 JWT authentication and role-based authorization |
| Operations | Health probes, Prometheus metrics, ECS-formatted logs, graceful shutdown |
| Delivery quality | Unit, architecture, and Testcontainers tests; coverage gate; SBOM; CI security scans |

## Architecture

```mermaid
flowchart LR
    Client["Warehouse UI / Order Service"] -->|"REST + JWT<br/>Idempotency-Key"| API["Spring MVC API"]
    API --> App["Application services"]
    App --> Domain["Inventory domain"]
    App -->|"single transaction"| PG[("PostgreSQL")]
    PG --> Stock["Stock + reservations"]
    PG --> Ledger["Movement ledger"]
    PG --> Outbox["Outbox events"]
    Publisher["Outbox publisher"] --> Outbox
    Publisher -->|"at-least-once"| Kafka[("Kafka")]
    API --> Obs["Actuator / Prometheus / ECS logs"]
```

The service uses a layered package structure:

```text
src/main/java/dev/retailflow/inventory
├── api/                 REST contracts and RFC 9457-style problem responses
├── application/         use cases, transactions, idempotency, expiry jobs
├── domain/              entities, state transitions, stock invariants
└── infrastructure/      persistence, security, Kafka, configuration, web filters
```

The architecture deliberately avoids a distributed cache. Inventory correctness stays
inside one PostgreSQL transaction. Kafka is an integration channel, not a second source
of truth. See [Architecture Decisions](docs/adr/README.md) for the tradeoffs.

## Core workflows

### Stock adjustment

1. An authenticated warehouse manager sends a receipt or write-off with an
   `Idempotency-Key`.
2. The service serializes and hashes the request.
3. A transaction-scoped PostgreSQL advisory lock serializes requests with the same key.
4. Stock invariants and the database constraints protect `on_hand`, `reserved`, and
   `available`.
5. The transaction persists the stock update, movement ledger entry, outbox event, and
   replayable response.

### Reservation

1. The order client requests one or more products at a warehouse.
2. Product IDs are processed in deterministic order to reduce deadlock risk.
3. Each stock row is versioned; a conflicting writer must retry with the same
   idempotency key.
4. Committing a reservation decrements both `on_hand` and `reserved`. Releasing or
   expiring it only decrements `reserved`.
5. The outbox publishes reservation events to `inventory.events.v1`.

## Quick start

### Requirements

- Docker with Compose v2
- `curl` and `jq` for the smoke test
- optional: JDK 21 for running Maven outside Docker

### Start the complete stack

```bash
cp .env.example .env
```

Replace every placeholder in `.env`. For the JWT secret, a local value can be generated
with:

```bash
openssl rand -base64 48
```

Then start PostgreSQL, Kafka, and the service:

```bash
docker compose up --build --detach
./scripts/smoke-test.sh
```

The smoke test verifies health, authentication, receipt, idempotent reservation replay,
reservation commit, and the final stock balance.

Useful URLs:

- API: <http://localhost:8080/api/v1>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- Health: <http://localhost:8080/actuator/health>
- Prometheus metrics: <http://localhost:8080/actuator/prometheus>

Stop the stack:

```bash
docker compose down
```

Add `--volumes` only when you intentionally want to remove the local PostgreSQL data
volume.

## API overview

All write endpoints require `Idempotency-Key` with 8–128 safe ASCII characters.
Authenticated requests use `Authorization: Bearer <token>`.

| Method | Path | Required role | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/token` | public | Exchange local credentials for a short-lived JWT |
| `POST` | `/api/v1/warehouses` | admin, warehouse manager | Create a warehouse |
| `POST` | `/api/v1/products` | admin, warehouse manager | Create a product |
| `POST` | `/api/v1/stocks/adjustments` | admin, warehouse manager | Receive or write off stock |
| `POST` | `/api/v1/stocks/transfers` | admin, warehouse manager | Transfer available stock |
| `GET` | `/api/v1/stocks` | authenticated | Search stock by warehouse and SKU |
| `GET` | `/api/v1/stocks/{id}/movements` | authenticated | Read the stock audit trail |
| `POST` | `/api/v1/reservations` | admin, order service | Reserve stock |
| `POST` | `/api/v1/reservations/{id}/commit` | admin, order service | Consume reserved stock |
| `POST` | `/api/v1/reservations/{id}/release` | admin, order service | Return reserved stock |

For an executable end-to-end example, read
[`scripts/smoke-test.sh`](scripts/smoke-test.sh). The generated OpenAPI document remains
the authoritative field-level contract.

### Error contract

Business and validation failures use `application/problem+json` and include a stable
machine-readable `code`. Examples include:

- `insufficient_stock`
- `idempotency_key_reused`
- `reservation_not_active`
- `concurrent_stock_update`
- `validation_failed`

The response also carries the correlation ID where available.

## Security model

The local runtime defines three users through environment variables:

| User | Role | Intended client |
| --- | --- | --- |
| `admin` | `ADMIN` | operational administration |
| `manager` | `WAREHOUSE_MANAGER` | warehouse workflow |
| `order-service` | `ORDER_SERVICE` | machine-to-machine reservations |

Passwords and the JWT key are never committed. `.env`, keystores, private keys, IDE
state, logs, and build output are ignored. The current in-memory identity store and
symmetric signing key are intentionally scoped to a self-contained portfolio service;
an external OIDC provider and asymmetric keys are the production migration path.

See [SECURITY.md](SECURITY.md) before reporting a vulnerability.

## Configuration

| Variable | Required | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | yes outside Compose defaults | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | yes | database user |
| `SPRING_DATASOURCE_PASSWORD` | yes | database password |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | yes | Kafka brokers |
| `JWT_SECRET` | yes | HS256 key, at least 32 characters |
| `ADMIN_PASSWORD` | yes | local admin credential |
| `MANAGER_PASSWORD` | yes | local warehouse credential |
| `ORDER_SERVICE_PASSWORD` | yes | local service credential |

`application-demo.yml` adds an opt-in Flyway location with non-sensitive catalog seed
data. Activate it only for disposable demonstrations:

```bash
SPRING_PROFILES_ACTIVE=demo docker compose up --build
```

## Quality gates

```bash
make test              # fast unit and architecture tests
make unit-verify       # build, lint, coverage, and SBOM without Docker-backed ITs
make integration-test  # full Maven gate; Docker required by Testcontainers
make security          # OWASP dependency vulnerability scan
make verify            # complete local quality gate
```

The test suite covers:

- stock and reservation invariants;
- idempotency replay and key misuse;
- audit/outbox persistence behavior;
- JWT claims and expiry;
- architecture dependency rules;
- Flyway migrations and a complete inventory workflow on PostgreSQL;
- concurrent attempts to reserve the last available units.

JaCoCo enforces at least 40% aggregate line coverage even when integration tests are
explicitly skipped. CI runs the integration tests, builds the Compose stack, and executes
the smoke scenario. The build emits a CycloneDX JSON SBOM under
`target/classes/META-INF/sbom/`.

### Current verification status

Verified locally on macOS with Java 21:

- clean compile and executable JAR packaging;
- 22 unit/architecture tests with zero failures;
- Spotless and Checkstyle 13 with zero violations;
- JaCoCo line coverage gate (44.3% without integration tests);
- OWASP Dependency-Check with no unsuppressed CVSS 7+ finding;
- integration-test source compilation.

Verified in the
[GitHub Actions CI workflow](https://github.com/vladimirDev23/retailflow-inventory/actions/workflows/ci.yml)
on Ubuntu 24.04:

- 22 unit/architecture tests and two PostgreSQL Testcontainers integration tests;
- Flyway migration against a clean PostgreSQL 17 database;
- the concurrent last-unit reservation scenario;
- Docker image build and complete PostgreSQL/Kafka/application Compose startup;
- the API smoke path for health, authentication, receipt, idempotent reservation,
  commit, and final stock balance;
- Kafka publication of the resulting transactional-outbox events, including the
  committed reservation payload.

The only dependency-scan suppression is time-bounded and scoped to
`CVE-2026-41115` in Kafka clients. The advisory itself states that the implementation is
correct and the discrepancy is in the documented consumer-group permission; this service
is producer-only. The suppression expires on 31 October 2026, and an unused suppression
fails the scan.

## Observability and operations

- Liveness and readiness probes are available through Spring Boot Actuator.
- Prometheus metrics include a stable `application=retailflow-inventory` tag.
- Console logs use ECS-compatible structured JSON.
- `X-Correlation-ID` is accepted or generated and propagated into ledger records.
- Graceful shutdown lets in-flight HTTP requests complete.
- The outbox records failed attempts and retries unpublished events.

Operational procedures and failure modes are documented in
[docs/runbook.md](docs/runbook.md).

## Important limitations

- One PostgreSQL database is a deliberate consistency boundary; this service is not
  multi-region active-active.
- Kafka delivery is at-least-once. Consumers must deduplicate by outbox event ID.
- Idempotency records have no retention job yet.
- Reservation expiry is a scheduled polling worker, not a precision timer.
- Local users and an HS256 key are not an enterprise identity platform.
- The service does not implement procurement, pricing, order ownership, or a warehouse
  user interface.

## Roadmap

- Add idempotency and outbox retention policies.
- Introduce external OIDC/JWKS configuration.
- Add consumer-contract tests with the RetailFlow order service.
- Add outbox lag and reservation-expiry metrics.
- Exercise backup/restore and Kafka-unavailable recovery in automated tests.

## Documentation

- [Architecture decisions](docs/adr/README.md)
- [Operational runbook](docs/runbook.md)
- [Contribution guide](CONTRIBUTING.md)
- [Resume evidence](RESUME_NOTES.md)
- [Change log](CHANGELOG.md)

## License

Licensed under the [MIT License](LICENSE).
