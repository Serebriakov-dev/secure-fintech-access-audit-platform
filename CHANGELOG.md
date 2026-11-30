# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-11-30

### Added

- governed access requests with risk and Separation of Duties policy evaluation;
- independent, role-based, multi-stage approvals and time-bound assignments;
- revocation, expiration, and durable transactional audit delivery through Kafka;
- searchable, tamper-evident audit evidence with end-to-end integrity verification;
- Keycloak OAuth2/OIDC security, API Gateway, Redis-backed BFF sessions, and GraphQL;
- PostgreSQL, Liquibase, gRPC, Testcontainers, metrics, traces, dashboards, and alerts;
- Docker Compose runtime, hardened Kubernetes and Helm delivery, and AWS EKS Terraform;
- vulnerability scanning, SBOM generation, provenance attestations, and dependency updates;
- automated end-to-end release verification and tag-driven release publication.

### Security

- deny-by-default policy handling for unknown entitlements;
- JWT issuer, audience, role, and object-level authorization checks;
- non-root read-only Kubernetes workloads and default-deny network policies;
- encrypted Terraform state, EKS Secrets, worker volumes, and private control-plane access;
- append-only audit persistence with a serialized SHA-256 evidence chain.

[1.0.0]: https://github.com/Serebriakov-dev/secure-fintech-access-audit-platform/releases/tag/v1.0.0
