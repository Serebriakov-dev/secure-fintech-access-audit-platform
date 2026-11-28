# Policy Decision Service

The `policy-service` exposes a versioned gRPC contract for synchronous access-policy decisions.
It owns decision logic and does not read the `access-service` database.

## Contract

`PolicyDecisionService.Evaluate` accepts:

- request and correlation identifiers;
- requester and target-user identifiers;
- target application and requested entitlement;
- requested duration;
- the target user's current entitlements.

It returns:

- `ALLOW`, `DENY`, or `REQUIRES_APPROVAL`;
- risk level and maximum allowed duration;
- stable reason codes and matched rule identifiers;
- the required approval roles;
- the policy version used for the decision.

## Initial Policy Rules

| Entitlement | Application | Risk | Maximum duration | Approval plan |
|---|---|---:|---:|---|
| `PAYMENT_VIEWER` | `PAYMENTS_CORE` | Low | 365 days | Automatic |
| `PAYMENT_INITIATOR` | `PAYMENTS_CORE` | Medium | 180 days | Manager |
| `PAYMENT_REVIEWER` | `PAYMENTS_CORE` | High | 90 days | Manager, application owner |
| `CUSTOMER_DATA_EXPORT` | `CUSTOMER_DATA` | High | 90 days | Manager, application owner |
| `TREASURY_ADMIN` | `TREASURY` | Critical | 30 days | Manager, application owner, security officer |

`PAYMENT_INITIATOR` and `PAYMENT_REVIEWER` are mutually exclusive. Unknown entitlements,
application mismatches, SoD conflicts, and excessive durations are denied by default.

## Local Endpoint

The Netty gRPC server listens on port `9090` by default. Override it with
`POLICY_GRPC_PORT`.

The versioned protobuf contract is owned by the shared `policy-contract` module. Both the
client and server compile against that module without creating a service-to-service build
dependency.

`access-service` calls this endpoint through a deadline-bound, fail-closed gRPC client and
persists the returned decision with the access request. See
[Access and Policy Integration](access-policy-integration.md).
