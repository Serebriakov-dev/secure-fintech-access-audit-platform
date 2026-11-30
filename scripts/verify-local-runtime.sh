#!/usr/bin/env bash
set -euo pipefail

readonly COMPOSE_FILE="${COMPOSE_FILE:-compose.yaml}"
readonly PROMETHEUS_TARGET_RETRIES="${PROMETHEUS_TARGET_RETRIES:-40}"
readonly PROMETHEUS_TARGET_RETRY_DELAY_SECONDS="${PROMETHEUS_TARGET_RETRY_DELAY_SECONDS:-3}"

require_url() {
  local name="$1"
  local url="$2"
  printf 'Checking %-20s ' "$name"
  curl --fail --silent --show-error \
    --retry 20 --retry-delay 3 --retry-all-errors \
    "$url" >/dev/null
  printf 'OK\n'
}

require_prometheus_target() {
  local job="$1"
  local response
  local attempt

  printf 'Checking %-20s ' "$job"
  for ((attempt = 1; attempt <= PROMETHEUS_TARGET_RETRIES; attempt++)); do
    if response="$(curl --fail --silent --show-error --get \
      --data-urlencode "query=up{job=\"${job}\"}" \
      http://localhost:9090/api/v1/query 2>/dev/null)" && \
      python3 -c '
import json
import sys

payload = json.load(sys.stdin)
results = payload.get("data", {}).get("result", [])
healthy = any(result.get("value", [None, "0"])[1] == "1" for result in results)
raise SystemExit(0 if healthy else 1)
' <<<"$response" >/dev/null 2>&1; then
      printf 'OK\n'
      return 0
    fi

    if ((attempt < PROMETHEUS_TARGET_RETRIES)); then
      sleep "$PROMETHEUS_TARGET_RETRY_DELAY_SECONDS"
    fi
  done

  printf 'FAILED\n' >&2
  printf 'Prometheus target is not healthy after %s attempts: %s\n' \
    "$PROMETHEUS_TARGET_RETRIES" "$job" >&2
  return 1
}

docker compose -f "$COMPOSE_FILE" config --quiet

require_url "Gateway health" "http://localhost:8081/actuator/health"
require_url "Keycloak realm" "http://localhost:8080/realms/secure-fintech/.well-known/openid-configuration"
require_url "Prometheus" "http://localhost:9090/-/ready"
require_url "Grafana" "http://localhost:3000/api/health"
require_url "Jaeger" "http://localhost:16686/"

for job in platform-gateway platform-bff platform-access platform-policy platform-audit; do
  require_prometheus_target "$job"
done

printf '\nLocal runtime is healthy.\n'
