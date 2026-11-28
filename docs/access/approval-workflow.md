# Access Approval Workflow

`access-service` records role-based approval decisions for access requests whose policy
decision is `REQUIRES_APPROVAL`.

## Endpoint

```http
POST /api/v1/access-requests/{requestId}/approvals
Authorization: Bearer <JWT>
Content-Type: application/json

{
  "approvalRole": "MANAGER",
  "decision": "APPROVE",
  "comment": "Business need confirmed"
}
```

Supported approval roles are `MANAGER`, `APPLICATION_OWNER`, and `SECURITY_OFFICER`.
The authenticated user must have the selected Keycloak realm role, and the role must be
required by the stored policy decision.

## State Transitions

```mermaid
stateDiagram-v2
    [*] --> PENDING: Policy requires approval
    PENDING --> PENDING: Some required roles approve
    PENDING --> APPROVED: Final required role approves
    PENDING --> DENIED: Any required role rejects
```

Each required role can record at most one decision for a request. Completed requests cannot
be changed through the approval endpoint.

The requester cannot approve their own request, and one person cannot satisfy multiple
approval stages even if their token contains several approval roles. These controls enforce
the four-eyes principle.

## Concurrency and Auditability

The request row is locked with `SELECT ... FOR UPDATE` while an approval is evaluated and
stored. Database uniqueness constraints on `(request_id, approval_role)` and
`(request_id, approver_id)` provide a second line of protection against duplicate concurrent
decisions and one person completing multiple stages.

Every accepted decision stores the approver, role, timestamp, decision, and optional comment.
It also publishes an `ACCESS_REQUEST_APPROVAL_RECORDED` audit event with the authenticated
user as the actor.
