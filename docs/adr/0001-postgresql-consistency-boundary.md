# ADR 0001: PostgreSQL is the inventory consistency boundary

- Status: Accepted
- Date: 2026-07-24

## Context

Receiving, reserving, releasing, and consuming stock update related values that must
never disagree. The movement ledger, idempotency result, and integration event also need
to describe the committed inventory state.

## Decision

Keep stock, reservations, movements, idempotency records, and outbox events in one
PostgreSQL database. A command commits all of those records in one local transaction.
Flyway owns the schema, while both domain checks and database constraints enforce
non-negative quantities and `reserved <= on_hand`.

## Consequences

- Correctness does not depend on distributed transactions.
- A successful API response can be replayed from the same committed state.
- PostgreSQL availability is required for every write.
- Horizontal application scaling remains possible, but database scaling and failover
  need explicit operational work.
- Splitting these tables across services would require a new consistency design, not
  only a schema move.
