#!/usr/bin/env bash
set -euo pipefail

readonly CHART_PATH="${CHART_PATH:-deploy/helm/secure-fintech-platform}"
readonly EXPECTED_DEPLOYMENTS=5

if ! command -v helm >/dev/null 2>&1; then
  printf 'helm is required to validate the platform chart\n' >&2
  exit 1
fi

rendered_manifest="$(mktemp)"
trap 'rm -f "$rendered_manifest"' EXIT

helm lint --strict "$CHART_PATH"
helm template platform "$CHART_PATH" \
  --namespace secure-fintech \
  | tee "$rendered_manifest" >/dev/null

deployment_count="$(awk '/^kind: Deployment[[:space:]]*$/ { count++ } END { print count + 0 }' "$rendered_manifest")"
if [[ "$deployment_count" -ne "$EXPECTED_DEPLOYMENTS" ]]; then
  printf 'expected %s deployments, rendered %s\n' \
    "$EXPECTED_DEPLOYMENTS" "$deployment_count" >&2
  exit 1
fi

required_controls=(
  'automountServiceAccountToken: false'
  'allowPrivilegeEscalation: false'
  'readOnlyRootFilesystem: true'
  'runAsNonRoot: true'
  'type: RuntimeDefault'
  'kind: HorizontalPodAutoscaler'
  'kind: NetworkPolicy'
  'kind: PodDisruptionBudget'
)

for control in "${required_controls[@]}"; do
  if ! grep -qF "$control" "$rendered_manifest"; then
    printf 'required delivery control is missing: %s\n' "$control" >&2
    exit 1
  fi
done

if grep -Eq 'image:.*:latest([[:space:]]|$)' "$rendered_manifest"; then
  printf 'mutable latest image tags are not allowed\n' >&2
  exit 1
fi

if grep -q '^kind: Secret$' "$rendered_manifest"; then
  printf 'the chart must reference externally managed secrets, not render them\n' >&2
  exit 1
fi

if grep -R --include='*.yml' --include='*.yaml' \
  -En 'uses:[[:space:]]+[^[:space:]]+@(v[0-9]|main|master)([[:space:]#]|$)' \
  .github/workflows; then
  printf 'GitHub Actions must be pinned to immutable commit SHAs\n' >&2
  exit 1
fi

printf 'Platform delivery configuration is valid.\n'
