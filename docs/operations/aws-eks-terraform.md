# AWS EKS Infrastructure with Terraform

## Purpose

This Terraform configuration provides a secure, reviewable AWS foundation for
the platform Helm chart. It creates the network and Kubernetes control plane;
stateful application dependencies and identity remain externally managed, as
described by the Kubernetes deployment contract.

The configuration is a production-shaped reference. Applying it creates
billable AWS resources, including EKS, EC2 worker nodes, and NAT gateways.
Validation and `terraform plan` do not create infrastructure.

## Architecture

```mermaid
flowchart TB
    Internet["Internet / corporate VPN"] --> ALB["Ingress load balancer"]
    subgraph VPC["Multi-AZ VPC"]
        Public["Public subnets<br/>load balancers and NAT"]
        Private["Private subnets<br/>managed worker nodes"]
        Control["Isolated subnets<br/>EKS control-plane interfaces"]
        ALB --> Private
        Private --> Control
    end
    Private --> External["Managed PostgreSQL, Kafka,<br/>Redis, Keycloak and OTLP"]
```

The EKS API is private by default. Public API access can be enabled only with a
non-empty CIDR allow-list, and `0.0.0.0/0` is rejected.

## Security controls

- Kubernetes Secrets are encrypted with a customer-managed KMS key.
- All EKS control-plane log types are retained in CloudWatch for 90 days.
- Cluster administration uses explicit EKS access entries for IAM roles.
- The cluster creator receives no implicit administrator access.
- Worker nodes run in private subnets with encrypted gp3 volumes.
- Instance Metadata Service v2 is mandatory.
- EKS deletion protection is enabled by default.
- Production rejects a single NAT gateway because it creates an AZ dependency.
- Terraform state is versioned, KMS-encrypted, private, TLS-only, and protected
  from accidental destruction.

## Prerequisites

- Terraform 1.10 or newer;
- TFLint 0.66 or newer;
- AWS CLI v2 with an authenticated deployment role;
- permissions to create IAM, VPC, EKS, EC2, KMS, CloudWatch, and S3 resources.

## Validate without AWS credentials

```bash
./scripts/validate-terraform.sh
```

The script checks formatting, initializes providers and modules without the
remote backend, validates both configurations, and runs the Terraform and AWS
TFLint rulesets. GitHub Actions additionally runs Trivy misconfiguration
scanning and blocks critical or high findings.

## Bootstrap remote state

The bootstrap configuration intentionally starts with local state because it
creates the remote-state bucket itself:

```bash
cd infra/aws/terraform/bootstrap
cp terraform.tfvars.example terraform.tfvars
terraform init
terraform plan -out bootstrap.tfplan
terraform apply bootstrap.tfplan
```

Record the bucket name and KMS key ARN from the outputs. Store the bootstrap
state securely; do not commit it.

## Prepare an environment

From `infra/aws/terraform`:

```bash
cp backend.hcl.example backend.hcl
cp terraform.tfvars.example terraform.tfvars
```

Replace the backend bucket and KMS key values. Set the real AWS account ID,
administrator IAM role, trusted EKS endpoint CIDR, tags, and capacity.
`terraform.tfvars` and `backend.hcl` are intentionally ignored by Git.

Initialize and inspect the plan:

```bash
terraform init -backend-config=backend.hcl
terraform plan -out platform.tfplan
terraform show platform.tfplan
```

Apply only after a reviewed plan:

```bash
terraform apply platform.tfplan
```

No GitHub workflow performs `terraform apply`; deployment requires a deliberate
human approval and an AWS deployment role.

## Connect and deploy the platform

Use the generated output command:

```bash
terraform output -raw configure_kubectl_command
aws eks update-kubeconfig \
  --region eu-central-1 \
  --name secure-fintech-production
```

Install the ingress controller, certificate management, monitoring stack,
External Secrets integration, and externally managed PostgreSQL, Kafka, Redis,
Keycloak, and OTLP services. Then deploy the application Helm chart by following
`docs/operations/kubernetes-deployment.md`.

For a private-only EKS endpoint, run `kubectl` and Helm from a VPN-connected
host or CI runner with VPC network access.

## Destroying an environment

Production has EKS deletion protection and the state bucket has
`prevent_destroy`. Destruction therefore requires two explicit configuration
changes and a reviewed plan. Never remove the state bucket before all resources
using that state have been safely destroyed.
