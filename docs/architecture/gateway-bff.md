# Gateway and Browser-Facing BFF

## Purpose

The gateway and BFF form the only browser-facing entry point. The browser never
stores a Keycloak access token. Keycloak authenticates the user through the
authorization-code flow and the BFF keeps the authorized client in a
server-side session.

## Request flow

1. The browser connects to the gateway.
2. The gateway validates or creates `X-Correlation-Id`, applies secure response
   headers, and routes the request to the BFF.
3. Spring Security redirects an unauthenticated browser to Keycloak.
4. After login, the BFF stores the authorized client in the HTTP session.
5. REST commands and GraphQL queries obtain or refresh the access token
   server-side and relay it to the access or audit service.
6. Internal services validate the JWT and enforce roles and object-level
   authorization independently.

## Browser API

| Endpoint | Responsibility |
|---|---|
| `GET /api/session` | Materialize the CSRF cookie and return session identity metadata |
| `POST /api/v1/access-requests` | Submit an access request |
| `POST /api/v1/access-requests/{id}/approvals` | Record an approval decision |
| `POST /api/v1/access-assignments/{id}/revocations` | Revoke an assignment |
| `POST /graphql` | Query the dashboard, requests, assignments, and audit evidence |

State-changing requests must send the `X-XSRF-TOKEN` header using the value
from the `XSRF-TOKEN` cookie.

## Session storage

Local development defaults to an in-memory session store. Set
`REDIS_SESSION_ENABLED=true` and configure `REDIS_HOST` and `REDIS_PORT` for
shared, restart-safe sessions in a multi-replica deployment.

## Security boundaries

- Only the BFF route is exposed by the gateway.
- Access tokens remain server-side.
- CSRF protection is enabled for browser commands.
- Session fixation protection migrates the session after authentication.
- Downstream services remain resource servers and repeat authorization checks.
- Correlation IDs are restricted to a safe character set and propagated
  end-to-end.
