# Local Runtime and Observability

## Purpose

The local runtime starts the complete platform and its infrastructure with one
Docker Compose command. It is intended for development, demonstrations, and
end-to-end verification. The credentials in this document are local-only and
must never be reused outside a developer machine.

## Runtime topology

| Component | Internal responsibility | Host URL |
|---|---|---|
| Gateway | Browser entry point | `http://localhost:8081` |
| Access Service | Secured local E2E API | `http://127.0.0.1:8083` |
| Audit Service | Secured local E2E API | `http://127.0.0.1:8084` |
| Keycloak | OAuth2/OIDC identity provider | `http://localhost:8080` |
| Grafana | Metrics and trace exploration | `http://localhost:3000` |
| Prometheus | Metrics and alert evaluation | `http://localhost:9090` |
| Jaeger | Distributed trace search | `http://localhost:16686` |
| PostgreSQL | Access and audit databases | internal only |
| Kafka | Audit event transport | internal only |
| Redis | Shared BFF sessions | internal only |

The browser enters through the gateway. Access and audit APIs are additionally
bound to the host loopback interface for automated local verification; they are
not published on external network interfaces. All other internal service ports
remain on the isolated Compose network.

## Start the platform

Copy the environment template if custom local passwords are required:

```bash
cp .env.example .env
```

Build and start the complete runtime:

```bash
docker compose up --build --detach
docker compose ps
./scripts/verify-local-runtime.sh
./scripts/verify-business-flow.sh
```

The first image build compiles the complete Maven reactor. Docker BuildKit
reuses that build layer for the five service images.

## Demonstration identities

| Username | Password | Roles |
|---|---|---|
| `requester` | `requester` | `ACCESS_REQUESTER` |
| `manager` | `manager` | `ACCESS_REQUESTER`, `MANAGER` |
| `owner` | `owner` | `ACCESS_REQUESTER`, `APPLICATION_OWNER` |
| `security` | `security` | `ACCESS_REQUESTER`, `SECURITY_OFFICER`, `ACCESS_ADMIN`, `AUDITOR` |

Begin an OAuth2 login at:

```text
http://localhost:8081/oauth2/authorization/keycloak
```

The BFF stores OAuth2 authorized-client state in Redis and keeps access tokens
out of the browser. Access and audit services validate the relayed JWT again.
The local-only `platform-e2e` client enables automated password-grant smoke tests.
It is deliberately limited to the imported development realm and must not be
created in production.

## Observability

Every service exposes liveness, readiness, and Prometheus endpoints. Prometheus
scrapes the internal service endpoints every 15 seconds. Grafana provisions:

- a Prometheus data source;
- a Jaeger data source;
- the `Secure FinTech Platform Overview` dashboard.

Services emit ECS JSON logs. When tracing is enabled, Spring Boot adds `traceId`
and `spanId` correlation fields. The BFF builds downstream clients from the
auto-configured `RestClient.Builder`, so W3C trace context is propagated to the
access and audit services.

Local trace sampling is set to 100% for demonstrations. Production environments
must use a lower rate and an authenticated, encrypted OTLP endpoint.

## Alerts

Prometheus evaluates three initial platform alerts:

- `PlatformServiceDown` after a target is unavailable for one minute;
- `PlatformHighServerErrorRate` when five-minute HTTP 5xx ratio exceeds 5%;
- `PlatformHighRequestLatency` when five-minute p95 exceeds two seconds.

### Service down

1. Run `docker compose ps` and identify the stopped or unhealthy container.
2. Inspect `docker compose logs --tail=200 <service>`.
3. Verify its PostgreSQL, Kafka, Redis, or Keycloak dependency.
4. Restart only the failed service after correcting the dependency.

### High error rate

1. Filter Grafana and Jaeger by the affected application and time range.
2. Inspect traces with error status and correlate their trace IDs with JSON logs.
3. Check downstream response status, database pool metrics, and Kafka health.

### High latency

1. Compare gateway, BFF, and downstream spans in Jaeger.
2. Check JVM heap, database connections, and request concurrency in Grafana.
3. Confirm that downstream timeouts remain bounded before increasing limits.

## Stop and reset

Stop containers while retaining local data:

```bash
docker compose down
```

Remove containers and all local runtime data:

```bash
docker compose down --volumes
```
