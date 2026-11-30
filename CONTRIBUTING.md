# Contributing

Thank you for your interest in the Secure FinTech Access & Audit Platform.

## Development Workflow

The repository uses the following long-lived branches:

- `main` contains stable and verified releases.
- `develop` is the integration branch for completed features.

All changes must be implemented in a dedicated branch created from `develop`.

Example:

```text
feature/short-description
```

Before opening a pull request:

```bash
./mvnw clean verify
docker compose config --quiet
./scripts/validate-platform-delivery.sh
./scripts/validate-terraform.sh
```

Changes that affect the runtime business flow must also pass:

```bash
docker compose up --build --detach --wait
./scripts/verify-local-runtime.sh
./scripts/verify-business-flow.sh
```

Pull requests target `develop`. Release promotion uses a separate reviewed pull
request from `develop` to `main`. Do not commit credentials, generated Terraform
state, local environment files, or unreviewed binary artifacts.
