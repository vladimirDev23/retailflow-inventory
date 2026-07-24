# RetailFlow Inventory Runbook

This runbook covers the self-contained Docker Compose environment. Production deployment
would additionally require managed secrets, backups, alerting, and a supported identity
provider.

## Service checks

```bash
curl --fail http://localhost:8080/actuator/health/liveness
curl --fail http://localhost:8080/actuator/health/readiness
docker compose ps
docker compose logs --tail=200 inventory
```

Healthy startup means PostgreSQL migrations completed, the application context started,
and the liveness endpoint returns `UP`. Kafka health affects event publication but does
not change already committed inventory data.

## Common failure modes

### Application never becomes ready

1. Inspect `docker compose ps` and inventory logs.
2. Confirm all required variables exist in `.env`.
3. Check PostgreSQL health and credentials.
4. Look for a Flyway validation failure. Never edit an applied migration; add a new one.
5. Confirm the configured JWT secret contains at least 32 characters.

### Writes return `concurrent_stock_update`

This is an expected optimistic-lock conflict, not silent data loss. Retry the same
logical request with the same `Idempotency-Key` and bounded backoff. Investigate if the
rate becomes sustained for one SKU.

### Writes return `idempotency_key_reused`

The client reused a key with a different payload. Generate one stable key per logical
command and preserve it only across exact retries.

### Kafka is unavailable

Inventory transactions continue to commit with durable outbox rows. Restore Kafka and
watch logs for successful retries. Query unpublished-event count before declaring
recovery:

```sql
select count(*) from outbox_events where published_at is null;
```

Do not manually mark events published unless downstream consistency has been reconciled.

### Reservations remain active after expiry

Check scheduler errors and application health. The worker polls, so expiration is not
instantaneous. Confirm the configured expiry delay and inspect active overdue rows:

```sql
select id, order_reference, expires_at
from reservations
where status = 'ACTIVE' and expires_at <= now()
order by expires_at;
```

### Database constraints reject a write

Treat this as an invariant breach. Capture the correlation ID and request, stop automated
retries for that command, and investigate the application path. Do not disable the
constraint to make the write succeed.

## Recovery and data handling

- PostgreSQL is the source of truth; back it up before destructive maintenance.
- `docker compose down` preserves the named volume.
- `docker compose down --volumes` deletes local database state and is only for an
  intentional disposable reset.
- Rebuilding the application container does not remove the PostgreSQL volume.
- Kafka events use at-least-once delivery; downstream replay must be idempotent.

## Operational signals to add before production

- unpublished outbox count and oldest-event age;
- optimistic-lock conflict rate by operation;
- active overdue reservation count;
- command latency and error rate;
- PostgreSQL pool saturation;
- backup age and restore-test result.
