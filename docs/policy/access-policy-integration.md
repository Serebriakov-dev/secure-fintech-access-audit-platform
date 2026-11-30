# Access and Policy Integration

`access-service` evaluates every new access request synchronously through the versioned
`PolicyDecisionService` gRPC contract before it stores the request.

```mermaid
sequenceDiagram
    actor User
    participant Access as access-service
    participant Policy as policy-service
    participant Database as PostgreSQL

    User->>Access: POST /api/v1/access-requests + JWT
    Access->>Policy: Evaluate (1.5 s deadline)
    Policy-->>Access: ALLOW, DENY, or REQUIRES_APPROVAL
    Access->>Database: Store request and policy evidence
    Access-->>User: 201 Created
```

## Workflow Mapping

| Policy decision | Access-request status | Meaning |
|---|---|---|
| `ALLOW` | `APPROVED` | The request can proceed without human approval. |
| `DENY` | `DENIED` | A policy rule prevents the requested access. |
| `REQUIRES_APPROVAL` | `PENDING` | The listed approval roles must review the request. |

The stored evidence includes the policy version, risk level, maximum duration, reason codes,
matched rules, and required approval roles. This makes the decision explainable and auditable
after policies change.

## Failure Behaviour

The client has a configurable deadline and fails closed. If `policy-service` is unavailable,
times out, or returns an invalid response, `access-service` returns HTTP `503` and does not
store the request. It never silently approves access without a valid policy decision.

Configuration:

```properties
POLICY_GRPC_TARGET=static://localhost:9090
POLICY_GRPC_TLS_ENABLED=false
POLICY_GRPC_DEADLINE=1500ms
```

TLS should be enabled outside local development.

## Current-entitlement Source

API clients cannot supply their own current entitlements because that would let an untrusted
caller hide a Separation of Duties conflict. Until the assignment lifecycle provides the
authoritative entitlement snapshot, `access-service` sends an empty snapshot. Catalog, risk,
duration, application-matching, and approval rules are already enforced; authoritative SoD
evaluation is completed when assignment storage is integrated.
