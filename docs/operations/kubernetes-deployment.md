# Kubernetes Deployment and Secure Container Delivery

## Purpose

The Helm chart deploys the five application services to Kubernetes while
keeping stateful and identity dependencies externally managed. This separation
matches production practice: PostgreSQL, Kafka, Redis, Keycloak, ingress,
certificates, and observability backends are platform capabilities rather than
application Pods maintained by this chart.

## Deployment topology

The public request path is:

```text
Ingress -> Gateway -> BFF -> Access/Audit -> Policy
```

Only the Gateway is exposed through an Ingress. ClusterIP Services keep the
remaining application interfaces private. NetworkPolicies allow only the
required inbound paths and monitoring access. External dependency egress is
left to the cluster or cloud network policy because its CIDRs are
environment-specific.

## Required infrastructure

Before installation, provide:

- Kubernetes 1.29 or newer;
- an ingress controller and a TLS certificate Secret;
- PostgreSQL databases for access and audit data;
- Kafka, Redis, and Keycloak;
- an OTLP/HTTP trace collector;
- Metrics Server when autoscaling is enabled;
- Prometheus Operator when `serviceMonitor.enabled=true`.

## Secret contract

The chart deliberately does not create credentials. Supply a Secret named by
`global.existingSecret` with these keys:

| Key | Consumer |
|---|---|
| `ACCESS_DB_PASSWORD` | Access Service PostgreSQL connection |
| `AUDIT_DB_PASSWORD` | Audit Service PostgreSQL connection |
| `KEYCLOAK_BFF_CLIENT_SECRET` | BFF confidential OAuth2 client |

Use External Secrets Operator, Secrets Store CSI Driver, or the cloud secret
manager in a real environment. The following command is acceptable only for a
temporary development cluster because literal values may remain in shell
history:

```bash
kubectl -n secure-fintech create secret generic secure-fintech-platform-secrets \
  --from-literal=ACCESS_DB_PASSWORD='replace-me' \
  --from-literal=AUDIT_DB_PASSWORD='replace-me' \
  --from-literal=KEYCLOAK_BFF_CLIENT_SECRET='replace-me'
```

## Validate the chart

Install Helm 3 and run:

```bash
./scripts/validate-platform-delivery.sh
```

The validation performs strict chart linting, renders all resources, verifies
that exactly five Deployments are present, checks mandatory workload controls,
rejects `latest` image tags, and rejects mutable GitHub Action references.

## Prepare production values

Copy the example without placing credentials in it:

```bash
cp deploy/helm/secure-fintech-platform/values-production.example.yaml \
  /tmp/secure-fintech-production.yaml
```

Replace the domain names, dependency endpoints, TLS Secret, and image tag. Use
the immutable `sha-<commit>` image tag created by the delivery workflow.

## Install or upgrade

Create and label the namespace before creating its Secret:

```bash
kubectl create namespace secure-fintech
kubectl label namespace secure-fintech \
  pod-security.kubernetes.io/enforce=restricted \
  pod-security.kubernetes.io/audit=restricted \
  pod-security.kubernetes.io/warn=restricted
```

Deploy atomically so a failed upgrade rolls back automatically:

```bash
helm upgrade --install platform \
  deploy/helm/secure-fintech-platform \
  --namespace secure-fintech \
  --values /tmp/secure-fintech-production.yaml \
  --atomic \
  --timeout 10m
```

Verify the rollout:

```bash
kubectl -n secure-fintech get deployments,pods,services,ingress
kubectl -n secure-fintech rollout status deployment/platform-secure-fintech-platform-gateway
curl --fail https://access.example.com/actuator/health
```

## Workload controls

Every application Pod has:

- a non-root UID/GID and RuntimeDefault seccomp profile;
- no privilege escalation and all Linux capabilities removed;
- a read-only root filesystem with a bounded in-memory `/tmp`;
- startup, readiness, and liveness probes;
- CPU and memory requests and limits;
- rolling updates with zero planned unavailability;
- a PodDisruptionBudget and zone-aware topology spread;
- Horizontal Pod Autoscaling on CPU and memory;
- no mounted Kubernetes API token.

## Delivery workflow

For pull requests, `Platform Delivery`:

1. lints and renders the Helm chart;
2. scans repository infrastructure configuration with Trivy;
3. builds all five service images;
4. fails on fixed critical image vulnerabilities;
5. creates an SPDX JSON SBOM for every image.

After a merge to `develop`, the workflow publishes commit-addressable images
to GHCR and creates GitHub/Sigstore provenance and SBOM attestations. All
third-party GitHub Actions are pinned to full commit SHAs.

Verify a published image with GitHub CLI:

```bash
gh attestation verify \
  oci://ghcr.io/serebriakov-dev/secure-fintech-access-audit-platform/gateway-service:sha-<commit> \
  --repo Serebriakov-dev/secure-fintech-access-audit-platform
```

## Rollback

Inspect release history and return to a known revision:

```bash
helm -n secure-fintech history platform
helm -n secure-fintech rollback platform <revision> --wait --timeout 10m
```

Application and infrastructure changes that require an incompatible database
migration must use a forward-fix plan; Helm rollback does not reverse Liquibase
changes.
