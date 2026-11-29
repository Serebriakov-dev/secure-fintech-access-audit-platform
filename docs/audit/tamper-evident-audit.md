# Tamper-Evident Audit and Query API

## Purpose

The Audit Service stores security-relevant events as an append-only,
cryptographically linked evidence stream. Authorized auditors can search the
stream and run an explicit end-to-end integrity verification.

## Hash chain

Each stored event receives:

- a strictly increasing `sequence_number`;
- the SHA-256 hash of the preceding event in `previous_hash`;
- its own SHA-256 `event_hash`.

The event hash covers the sequence number, previous hash, event identifier,
schema version, occurrence and receipt times, correlation identifier, source
service, actor, action, resource, and outcome. PostgreSQL `pgcrypto` calculates
the hash from a canonical JSON array.

The first event points to a 64-character zero genesis hash. A single
`audit_chain_state` row is locked before every append, serializing concurrent
Kafka consumers and preventing forks. Duplicate event identifiers are ignored
without consuming a sequence number.

Existing audit rows are deterministically backfilled during the Liquibase
migration in occurrence and receipt order.

## Integrity verification

`POST /api/v1/audit-integrity/verifications` performs a repeatable-read scan
and verifies:

1. sequence numbers are contiguous;
2. every `previous_hash` equals the preceding stored hash;
3. every stored event hash equals a fresh database calculation;
4. the persisted chain head equals the final verified event.

The response is `VALID` or `BROKEN`. A broken response includes the first
affected sequence, reason, expected value, and stored value.

## Query API

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/audit-events` | Search and page through audit evidence. |
| `GET` | `/api/v1/audit-events/{eventId}` | Read a single event and its integrity metadata. |
| `POST` | `/api/v1/audit-integrity/verifications` | Verify the complete hash chain. |

Search filters:

- `correlationId`
- `sourceService`
- `actorId`
- `action`
- `resourceType`
- `resourceId`
- `outcome`
- `occurredFrom` and `occurredTo` as ISO-8601 instants
- `page` and `size` with a maximum page size of 200

All endpoints require a valid Keycloak JWT with `AUDITOR` or
`SECURITY_OFFICER`.

## Database protection

The existing PostgreSQL trigger rejects updates and deletes. The hash chain
adds detection if that trigger is accidentally disabled or bypassed. Integration
tests modify a protected row with the trigger disabled and confirm that the
verification reports `EVENT_HASH_MISMATCH`.

## Threat-model boundary

The chain detects ordinary application bugs, unauthorized SQL mutation, broken
links, missing rows, and an inconsistent chain head. A database superuser who
can replace all rows, the hash function, and the chain head can rebuild the
chain. Protection against that actor requires periodically exporting and
signing chain anchors in an external immutable store; that belongs to the cloud
delivery milestone.
