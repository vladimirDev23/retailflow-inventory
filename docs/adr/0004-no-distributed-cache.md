# ADR 0004: Do not add a distributed cache to the write path

- Status: Accepted
- Date: 2026-07-24

## Context

A cache such as Redis could reduce some reads, but inventory values change frequently and
stale availability can cause incorrect operational decisions. A cache would also add
invalidation rules, another runtime dependency, and a new failure mode.

## Decision

Do not cache stock or reservation state. Query PostgreSQL, using indexes and pagination.
Do not use Redis for idempotency; durable idempotency responses belong to the same
transaction as the command.

## Consequences

- There is one authoritative answer for stock.
- Local development and operations need fewer moving parts.
- Database read capacity must be observed and tuned.
- A read cache may be reconsidered only for explicitly stale-tolerant projections, with
  a documented freshness contract and measured bottleneck.
