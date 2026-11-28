# Transactional Audit Outbox

`access-service` uses a transactional outbox to prevent a committed access decision from
losing its audit event when Kafka is unavailable.

## Delivery Flow

```mermaid
sequenceDiagram
    participant API as Access Service
    participant DB as PostgreSQL
    participant Relay as Outbox Relay
    participant Kafka
    participant Audit as Audit Service

    API->>DB: Store business change and audit event
    DB-->>API: Commit one transaction
    Relay->>DB: Claim pending events
    Relay->>Kafka: Publish audit event
    Kafka-->>Relay: Acknowledge
    Relay->>DB: Mark event PUBLISHED
    Kafka->>Audit: Deliver event
    Audit->>Audit: Deduplicate by event_id
```

The request or approval and its audit event are committed atomically in PostgreSQL. The API
therefore does not depend on Kafka availability and cannot commit business data without a
corresponding durable audit record.

## Concurrency and Recovery

The relay claims small batches with `FOR UPDATE SKIP LOCKED`. Multiple service instances can
work concurrently without deliberately processing the same row. Each claim records a unique
worker identifier and a lock timestamp.

If a process stops after claiming a row, another worker can reclaim it after the configured
lock timeout. If the process stops after Kafka accepts the message but before PostgreSQL is
updated, the message can be delivered again. This is expected **at-least-once delivery**;
`audit-service` safely ignores duplicates using the stable `event_id` primary key.

## Retries and Operations

Failed publications are rescheduled with capped exponential backoff. After the configured
maximum number of attempts, the row enters `FAILED` and remains available for operational
inspection. Successfully published rows remain temporarily for diagnostics and are deleted
after the retention period.

Important configuration properties:

| Property | Default | Purpose |
|---|---:|---|
| `app.audit.outbox.poll-interval` | `1s` | Delay between relay polls |
| `app.audit.outbox.batch-size` | `25` | Maximum events claimed per poll |
| `app.audit.outbox.lock-timeout` | `5m` | Time before an abandoned claim is recoverable |
| `app.audit.outbox.send-timeout` | `5s` | Kafka acknowledgement timeout |
| `app.audit.outbox.max-attempts` | `10` | Attempts before an event becomes `FAILED` |
| `app.audit.outbox.initial-retry-delay` | `1s` | First retry delay |
| `app.audit.outbox.max-retry-delay` | `5m` | Retry delay cap |
| `app.audit.outbox.retention` | `7d` | Retention for published rows |

The relay can be disabled with `app.audit.outbox.enabled=false`, which is useful for
maintenance and isolated integration tests. Pending rows remain durable and are delivered
when the relay is enabled again.
