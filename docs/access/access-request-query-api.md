# Access Request Query API

The query API exposes access-request state without weakening row-level authorization.
All endpoints require a valid Keycloak JWT.

## Endpoints

### Request details

```http
GET /api/v1/access-requests/{requestId}
```

Returns the stored request, policy decision, required approval roles, and recorded approval
history. The request is visible only to:

- the requester;
- the target user;
- an approver holding one of the required roles;
- a user with the `AUDITOR` realm role.

An unauthorized request is returned as `404 Not Found` to avoid disclosing whether another
user's request exists.

### My requests

```http
GET /api/v1/access-requests?status=PENDING&page=0&size=20
```

The authenticated JWT subject is always used as `requesterId`; clients cannot query another
user by supplying an identifier. `status` is optional. Supported values are `PENDING`,
`APPROVED`, and `DENIED`. Page numbers start at zero and page size is limited to 100.

### Approval queue

```http
GET /api/v1/access-requests/approval-queue?page=0&size=20
```

The endpoint requires `MANAGER`, `APPLICATION_OWNER`, or `SECURITY_OFFICER`. It returns only
pending requests for which at least one role from the caller's JWT is still required. The
query excludes requests created by the caller, roles that already have a decision, and
requests on which the caller has already acted.

### Approval history

```http
GET /api/v1/access-requests/{requestId}/approvals
```

Uses the same row-level visibility rules as the details endpoint and returns decisions in
chronological order.

## Pagination Response

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Queries use deterministic ordering and dedicated PostgreSQL indexes for requester/status
lookups and approval-queue scans.
