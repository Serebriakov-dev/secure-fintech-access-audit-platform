# Secure FinTech Access & Audit Platform

Cloud-native access governance and tamper-evident audit platform for regulated financial environments.

> **Project status:** Version 1.0 release-ready. Secure access requests, Keycloak JWT validation,
> gRPC policy evaluation, multi-stage approvals, time-bound access assignments, secured
> query APIs, transactional audit delivery, and tamper-evident searchable audit persistence
> are implemented behind a browser-facing OAuth2 BFF and API Gateway, with a complete
> observable local runtime, a hardened Helm deployment, Terraform-based AWS EKS
> infrastructure, automated end-to-end verification, and an attested release pipeline.

## Overview

The platform manages business entitlement requests, evaluates security policies, coordinates risk-based approvals, creates time-bound access assignments, and records security-relevant actions in a tamper-evident audit trail.

The project is designed as an engineering portfolio project focused on modern Java, application security, distributed systems, cloud-native deployment, observability, and DevSecOps.

## Core Capabilities

- OAuth2/OIDC authentication with Keycloak
- platform roles and object-level authorization
- business entitlement catalog
- access request and approval workflows
- Separation of Duties policy evaluation
- risk-based and multi-stage approvals
- time-bound assignments, revocation, and expiration
- gRPC-based policy decisions
- transactional outbox
- Kafka-based audit event delivery
- idempotent event processing
- tamper-evident audit storage
- REST command APIs
- GraphQL dashboard and audit queries
- API Gateway and browser-facing BFF
- distributed tracing, metrics, and structured logging
- Docker Compose, Kubernetes, Helm, and Terraform
- security-focused CI/CD and software supply-chain controls

## Services

| Service | Responsibility |
|---|---|
| `gateway-service` | Edge routing, traffic controls, security headers, rate limiting, and correlation context |
| `bff-service` | Browser-facing REST commands, GraphQL queries, secure sessions, and response aggregation |
| `access-service` | Entitlement catalog, access requests, approvals, assignments, and provisioning workflow |
| `policy-service` | Separation of Duties, risk evaluation, duration limits, and approval requirements |
| `audit-service` | Kafka event processing, audit search, deduplication, and tamper-evidence verification |

## Technology Baseline

- Java 25 LTS
- Spring Boot 4.1
- Spring Cloud Gateway
- Spring Security
- Spring for GraphQL
- Spring gRPC
- Spring for Apache Kafka
- PostgreSQL and Liquibase
- Keycloak
- Redis
- Docker Compose
- Kubernetes and Helm
- Terraform and AWS EKS
- OpenTelemetry, Prometheus, and Grafana
- Maven and GitHub Actions

## Architecture

The current architecture foundation includes:

- [System Context](docs/architecture/system-context.md)
- [Container View](docs/architecture/container-view.md)
- [Domain Glossary](docs/architecture/domain-glossary.md)
- [Quality Attributes](docs/architecture/quality-attributes.md)
- [Architecture Decision Records](docs/adr/README.md)
- [Keycloak protection for Access Service](docs/security/keycloak-access-service.md)
- [Policy Decision Service](docs/policy/policy-decision-service.md)
- [Access and Policy Integration](docs/policy/access-policy-integration.md)
- [Access Approval Workflow](docs/access/approval-workflow.md)
- [Access Request Query API](docs/access/access-request-query-api.md)
- [Access Assignment Lifecycle](docs/access/access-assignment-lifecycle.md)
- [Transactional Audit Outbox](docs/audit/transactional-outbox.md)
- [Tamper-Evident Audit and Query API](docs/audit/tamper-evident-audit.md)
- [Gateway and Browser BFF](docs/architecture/gateway-bff.md)
- [Local Runtime and Observability](docs/operations/local-runtime.md)
- [Kubernetes Deployment and Secure Delivery](docs/operations/kubernetes-deployment.md)
- [AWS EKS Infrastructure with Terraform](docs/operations/aws-eks-terraform.md)
- [End-to-End Release Verification](docs/operations/end-to-end-release-verification.md)

Architecture changes are recorded through explicit Architecture Decision Records.

## Development Approach

The platform is implemented incrementally through independently reviewable Pull Requests. Each milestone must leave the repository in a working and demonstrable state.

All source code, documentation, commits, Pull Requests, and technical discussions stored in the repository are written in English.

## Milestone Status

**Milestone 1 — Secure access decision and approval workflow**

Implemented capabilities:

- protected access-request API
- risk and Separation of Duties policy evaluation
- multi-stage approval workflow
- durable policy and approval evidence
- time-bound assignment, revocation, and automatic expiration
- reliable security-relevant Kafka audit events through a transactional outbox
- integration tests with PostgreSQL Testcontainers

**Milestone 2 — Searchable and tamper-evident audit evidence**

Implemented capabilities:

- append-only audit persistence and idempotent Kafka ingestion
- serialized SHA-256 hash-chain construction and legacy-event backfill
- secured, filterable audit query APIs
- explicit end-to-end integrity verification
- PostgreSQL and security integration tests

**Milestone 3 — Gateway and browser-facing BFF**

Implemented capabilities:

- Spring Cloud Gateway edge routing, secure response headers, CORS, and correlation IDs
- Keycloak authorization-code login with server-side browser sessions
- Redis-ready Spring Session configuration
- OAuth2 token relay to internal resource servers
- REST command façade and aggregated GraphQL dashboard/query API
- downstream timeouts and transparent error propagation

**Milestone 4 — Observability and local platform runtime**

Implemented capabilities:

- reproducible multi-stage container image for all five services
- one-command Docker Compose runtime with PostgreSQL, Kafka, Keycloak, and Redis
- preconfigured local Keycloak realm, clients, roles, and demonstration users
- Prometheus metrics and alert rules for availability, errors, and latency
- OpenTelemetry trace export through an OTel Collector to Jaeger
- provisioned Grafana data sources and platform overview dashboard
- ECS-structured logs, trace correlation, health probes, and graceful shutdown
- automated local-runtime verification script and operator runbook

**Milestone 5 — Kubernetes, Helm, and security-focused CI/CD**

Implemented capabilities:

- production-oriented Helm chart for all five platform services
- non-root, read-only workloads with bounded resources and health probes
- rolling updates, disruption budgets, autoscaling, topology spread, and ingress TLS
- default-deny ingress isolation with explicit service-to-service paths
- schema-validated configuration and externally managed Kubernetes secrets
- pull-request image builds with critical-vulnerability scanning and SPDX SBOMs
- immutable GitHub Action references and automated dependency updates
- GHCR publication with signed GitHub provenance and SBOM attestations

**Milestone 6 — Terraform and AWS EKS foundation**

Implemented capabilities:

- versioned Terraform for a multi-AZ AWS VPC and private EKS control plane
- encrypted Kubernetes Secrets, control-plane logging, and deletion protection
- private managed worker nodes with encrypted volumes and IMDSv2 enforcement
- explicit IAM access entries instead of legacy `aws-auth` administration
- encrypted, versioned S3 remote-state bootstrap with native state locking
- cost-aware development and highly available production NAT options
- reproducible formatting, validation, linting, and infrastructure security scanning

**Milestone 7 — End-to-end release verification and portfolio handoff**

Implemented capabilities:

- automated role-specific Keycloak authentication for local verification
- a complete request, policy, approval, assignment, revocation, and audit scenario
- explicit negative authorization verification for protected audit data
- asynchronous transactional-outbox and Kafka delivery verification
- tamper-evident audit-chain verification after the complete business flow
- GitHub Actions execution with failure logs retained as diagnostic artifacts
- versioned Maven, container, and Helm release metadata
- tag-driven GHCR image publication, SBOM and provenance attestations, and GitHub releases

## Release verification

Start a clean local runtime and execute the same business scenario used by CI:

```bash
docker compose down --volumes
docker compose up --build --detach --wait
./scripts/verify-local-runtime.sh
./scripts/verify-business-flow.sh
```

The first command removes local development data. It does not affect AWS or any
external environment. See the [release verification runbook](docs/operations/end-to-end-release-verification.md)
for the tested flow and release procedure.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
