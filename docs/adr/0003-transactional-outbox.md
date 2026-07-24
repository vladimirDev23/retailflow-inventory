# ADR 0003: Publish Kafka events through a transactional outbox

- Status: Accepted
- Date: 2026-07-24

## Context

Publishing directly to Kafka inside a database transaction creates a dual-write problem.
The database can commit while Kafka fails, or Kafka can accept an event before the
database rolls back.

## Decision

Write the domain event to `outbox_events` in the same PostgreSQL transaction as the
inventory change. A scheduled publisher reads unpublished rows and sends them to
`inventory.events.v1`. Only a confirmed Kafka send marks the event as published.

## Consequences

- A committed inventory change always has a durable event waiting to be published.
- Delivery is at-least-once, so consumers must deduplicate by event ID.
- Publication is asynchronous and introduces measurable lag.
- The current polling publisher is intentionally simple. At larger scale, options include
  `SKIP LOCKED`, partitioned workers, or change-data capture.
- Failed attempts remain visible for operations and are retried.
