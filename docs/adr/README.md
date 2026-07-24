# Architecture Decision Records

Architecture decisions are immutable once accepted. A later decision may supersede one,
but the original context stays visible.

| ADR | Decision | Status |
| --- | --- | --- |
| [0001](0001-postgresql-consistency-boundary.md) | PostgreSQL is the inventory consistency boundary | Accepted |
| [0002](0002-optimistic-locking.md) | Use optimistic locking for concurrent stock writes | Accepted |
| [0003](0003-transactional-outbox.md) | Publish Kafka events through a transactional outbox | Accepted |
| [0004](0004-no-distributed-cache.md) | Do not add a distributed cache to the write path | Accepted |
