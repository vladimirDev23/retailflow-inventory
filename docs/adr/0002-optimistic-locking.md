# ADR 0002: Use optimistic locking for concurrent stock writes

- Status: Accepted
- Date: 2026-07-24

## Context

Two requests can read the same available quantity and both attempt to reserve or write
off it. Pessimistic locks simplify that race but hold database locks while application
logic executes and can reduce throughput under contention.

## Decision

Version stock rows and reservations with JPA `@Version`. Process reservation product IDs
in deterministic order. If another transaction commits first, return a stable
`concurrent_stock_update` conflict and require the client to retry with the same
idempotency key.

Idempotency keys themselves use PostgreSQL transaction-scoped advisory locks. That lock
solves duplicate execution of one logical command; it does not replace stock-row
concurrency control.

## Consequences

- Uncontended writes avoid explicit row-lock waits.
- Conflicts are observable and retryable rather than silently overwriting state.
- Clients need bounded retry behavior.
- Highly contended SKUs may justify a future compare-and-update SQL strategy or
  short-lived pessimistic locking, supported by measured evidence.
- A PostgreSQL Testcontainers scenario exercises competition for the last available
  units.
