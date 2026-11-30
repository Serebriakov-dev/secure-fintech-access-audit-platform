# Access Assignment Lifecycle

## Purpose

An approved access request becomes a durable, time-bound access assignment.
Assignments provide the evidence required to answer who has which entitlement,
for which application, why it was granted, and when it must end.

## Granting

The Access Service creates an assignment in the same database transaction as
the request state change:

- an `ALLOW` policy decision grants access immediately;
- a `REQUIRES_APPROVAL` decision grants access after the final required role
  approves;
- a `DENY` decision never creates an assignment.

The effective duration is the lower of the requested duration and the maximum
duration returned by the Policy Service. A unique constraint on `request_id`
makes grant processing idempotent.

## States

| State | Meaning |
|---|---|
| `ACTIVE` | The entitlement is currently assigned. |
| `REVOKED` | An administrator or security officer ended access early. |
| `EXPIRED` | The configured validity period ended automatically. |

Terminal assignments are immutable. Repeated revocation returns `409 Conflict`.

## API

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/access-assignments` | List assignments visible to the caller. |
| `GET` | `/api/v1/access-assignments/{assignmentId}` | Read one visible assignment. |
| `POST` | `/api/v1/access-assignments/{assignmentId}/revocations` | Revoke active access with a reason. |

Query parameters are `status`, `page`, and `size`. Page size is limited to 100.

Requesters and target users see assignments related to themselves.
`ACCESS_ADMIN`, `SECURITY_OFFICER`, and `AUDITOR` may query all assignments.
Only `ACCESS_ADMIN` and `SECURITY_OFFICER` may revoke access.

## Expiration

A scheduled job atomically claims due active assignments with PostgreSQL
`FOR UPDATE SKIP LOCKED`, changes them to `EXPIRED`, and processes at most the
configured batch size. This permits multiple Access Service instances to run
without expiring the same assignment twice.

Configuration:

```properties
app.access.assignment-expiration.enabled=true
app.access.assignment-expiration.poll-interval=30s
app.access.assignment-expiration.batch-size=100
```

## Audit guarantees

Grant, revocation, and expiration enqueue `ACCESS_GRANTED`, `ACCESS_REVOKED`,
and `ACCESS_EXPIRED` events through the transactional outbox. Assignment state
and its audit event therefore commit or roll back together.

## Failure and concurrency behaviour

- one request can create at most one assignment;
- assignment rows are locked before revocation;
- only `ACTIVE` assignments may be revoked or expired;
- unauthorized detail reads return `404` to avoid leaking assignment IDs;
- Kafka outages do not roll back committed assignments because the outbox relay
  retries delivery independently.
