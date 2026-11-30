# End-to-End Release Verification

## Purpose

The release verification proves that the platform works as one distributed
system rather than as isolated services. It covers identity, authorization,
REST, gRPC, PostgreSQL, the transactional outbox, Kafka, audit persistence, and
hash-chain verification.

## Verified scenario

1. Keycloak issues audience-restricted JWTs for four demonstration identities.
2. A requester is denied access to the protected audit API.
3. The requester submits a `PAYMENT_INITIATOR` request for `PAYMENTS_CORE`.
4. Access Service calls Policy Service over gRPC and receives `REQUIRES_APPROVAL`.
5. An independent manager approves the request.
6. Access Service creates a time-bound assignment.
7. A security officer locates and revokes the assignment.
8. The transactional outbox publishes all security events to Kafka.
9. Audit Service consumes, stores, and cryptographically links the events.
10. Audit Service verifies the complete evidence chain as `VALID`.

## Local execution

Requirements:

- Docker with Compose v2;
- `curl`;
- Python 3.

Create a clean runtime so Keycloak imports the current local realm:

```bash
docker compose down --volumes
docker compose up --build --detach --wait
```

`docker compose down --volumes` deletes only the local Compose databases,
sessions, Kafka data, and observability data. It does not contact AWS.

Run both verification layers:

```bash
./scripts/verify-local-runtime.sh
./scripts/verify-business-flow.sh
```

Expected final output:

```text
End-to-end business flow is valid.
```

If verification fails, inspect the current runtime before resetting it:

```bash
docker compose ps --all
docker compose logs --tail=300 access-service policy-service audit-service kafka keycloak
```

## CI execution

The `End-to-End Verification` workflow builds and starts the complete platform
for relevant pull requests. It runs health and business-flow verification,
uploads container logs when a check fails, and removes all runner-local data.

## Version 1.0 release

After all checks pass and `develop` is promoted to `main`, create and push an
annotated release tag:

```bash
git switch main
git pull --ff-only origin main
git tag -a v1.0.0 -m "Secure FinTech Access and Audit Platform v1.0.0"
git push origin v1.0.0
```

The `Release` workflow then:

- re-runs the Maven and Helm release checks;
- publishes all five versioned images to GHCR;
- attaches build-provenance and SPDX SBOM attestations;
- packages the Helm chart and publishes its SHA-256 checksum;
- creates the GitHub release.

Do not create the release tag from an unreviewed feature branch.
