# Security Policy

## Project Status

Version 1.0 is the first portfolio release of the Secure FinTech Access & Audit
Platform. The repository demonstrates production-oriented controls, but running
it in a regulated production environment still requires organization-specific
threat modelling, compliance review, secrets, certificates, and operational
ownership.

## Supported Versions

| Version | Supported |
|---|---|
| `1.0.x` | Yes |
| `< 1.0` | No |

Only the latest stable minor release receives security fixes.

## Reporting a Vulnerability

Please do not report security vulnerabilities through public GitHub issues.

Use GitHub private vulnerability reporting when it is enabled for this repository.

A vulnerability report should include:

- the affected component;
- a description of the vulnerability;
- steps to reproduce the issue;
- the potential security impact;
- a suggested mitigation, if available.

## Security Scope

Security-sensitive areas include:

- authentication and token validation;
- authorization and object-level access control;
- policy decisions and Separation of Duties;
- access request and approval workflows;
- Kafka event processing;
- audit integrity;
- secrets and configuration;
- container and infrastructure security;
- CI/CD and software supply-chain controls.

## Responsible Disclosure

Please allow sufficient time for investigation and remediation before publicly disclosing a vulnerability.
