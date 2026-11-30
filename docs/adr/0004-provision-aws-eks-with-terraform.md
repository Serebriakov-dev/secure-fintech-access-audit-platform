# ADR 0004: Provision the Cloud Runtime with Terraform and Amazon EKS

- **Status:** Accepted
- **Date:** 2026-11-29

## Context

The platform already has reproducible containers and a hardened Helm chart, but
it needs a reviewable cloud infrastructure reference. Manual console setup would
be difficult to reproduce, audit, and safely remove. A portfolio implementation
must also demonstrate controls for state protection, identity, networking,
encryption, and automated validation without requiring a live cloud deployment
for every pull request.

## Decision

Use Terraform to provision a multi-availability-zone AWS VPC and Amazon EKS
cluster. Run application worker nodes only in private subnets and place EKS
control-plane network interfaces in isolated subnets. Keep the Kubernetes API
private by default and use EKS access entries for explicit IAM role access.

Encrypt cluster secrets and Terraform state with customer-managed KMS keys.
Store remote state in a private, versioned S3 bucket with native S3 state
locking. Use the existing Helm chart as the independent application deployment
unit; Terraform does not embed credentials or create application Secrets.

CI performs formatting, initialization without the backend, static validation,
TFLint analysis, and Trivy misconfiguration scanning. CI never runs
`terraform apply`.

## Consequences

### Positive

- infrastructure changes are versioned, reviewable, and reproducible;
- the cluster uses explicit identity and encrypted state by default;
- development can use one NAT gateway while production requires per-AZ NAT;
- the Helm chart remains portable to Kubernetes environments outside AWS;
- pull requests validate infrastructure without AWS credentials or cloud cost.

### Negative

- EKS, EC2, and NAT gateways create material costs when applied;
- private EKS access requires a VPN, bastion, or VPC-connected runner;
- managed PostgreSQL, Kafka, Redis, Keycloak, ingress, and observability remain
  separate platform dependencies;
- operators must manage state-bootstrap credentials and lifecycle deliberately.

## Alternatives considered

- **Manual AWS console configuration:** rejected because it is not reproducible
  or suitable for audited change control.
- **EKS Auto Mode:** not selected so worker capacity and node hardening remain
  explicit and inspectable.
- **Terraform-managed Helm release:** deferred to keep infrastructure and
  application promotion independently reviewable.
- **Self-managed Kubernetes on EC2:** rejected because it adds control-plane
  maintenance without improving the portfolio objective.
