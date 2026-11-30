#!/usr/bin/env bash
set -euo pipefail

REPOSITORY_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly REPOSITORY_ROOT
readonly TERRAFORM_ROOT="${REPOSITORY_ROOT}/infra/aws/terraform"
readonly BOOTSTRAP_ROOT="${TERRAFORM_ROOT}/bootstrap"
readonly TFLINT_CONFIG="${REPOSITORY_ROOT}/.tflint.hcl"

for command_name in terraform tflint; do
  if ! command -v "${command_name}" >/dev/null 2>&1; then
    printf '%s is required to validate the AWS infrastructure\n' "${command_name}" >&2
    exit 1
  fi
done

printf '==> Checking Terraform formatting\n'
terraform fmt -check -recursive "${TERRAFORM_ROOT}"

validate_directory() {
  local directory="$1"

  printf '==> Initializing %s\n' "${directory#"${REPOSITORY_ROOT}"/}"
  terraform -chdir="${directory}" init -backend=false -input=false

  printf '==> Validating %s\n' "${directory#"${REPOSITORY_ROOT}"/}"
  terraform -chdir="${directory}" validate

  printf '==> Linting %s\n' "${directory#"${REPOSITORY_ROOT}"/}"
  (
    cd "${directory}"
    tflint --config="${TFLINT_CONFIG}"
  )
}

printf '==> Initializing TFLint plugins\n'
tflint --init --config="${TFLINT_CONFIG}"

validate_directory "${TERRAFORM_ROOT}"
validate_directory "${BOOTSTRAP_ROOT}"

printf 'AWS Terraform configuration is valid.\n'
