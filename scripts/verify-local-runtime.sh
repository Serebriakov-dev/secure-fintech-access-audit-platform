#!/usr/bin/env bash
set -euo pipefail

readonly COMPOSE_FILE="${COMPOSE_FILE:-compose.yaml}"

require_url() {
  local name="$1"
  local url="$2"
  printf 'Checking %-20s ' "$name"
  curl --fail --silent --show-error \
    --retry 20 --retry-delay 3 --retry-all-errors \
    "$url" >/dev/null
  printf 'OK\n'
}

docker compose -f "$COMPOSE_FILE" config --quiet

require_url "Gateway health" "http://localhost:8081/actuator/health"
require_url "Keycloak realm" "http://localhost:8080/realms/secure-fintech/.well-known/openid-configuration"
require_url "Prometheus" "http://localhost:9090/-/ready"
require_url "Grafana" "http://localhost:3000/api/health"
require_url "Jaeger" "http://localhost:16686/"

for job in platform-gateway platform-bff platform-access platform-policy platform-audit; do
  response="$(curl --fail --silent --show-error --get \
    --data-urlencode "query=up{job=\"${job}\"}" \
    http://localhost:9090/api/v1/query)"
  python3 -c '
import json
import sys

job = sys.argv[1]
payload = json.load(sys.stdin)
results = payload["data"]["result"]
if not results or results[0]["value"][1] != "1":
    raise SystemExit(f"Prometheus target is not healthy: {job}")
print(f"Checking {job:<20} OK")
' "$job" <<<"$response"
done

printf '\nLocal runtime is healthy.\n'
