#!/usr/bin/env bash
set -euo pipefail

readonly KEYCLOAK_URL="${KEYCLOAK_URL:-http://localhost:8080}"
readonly ACCESS_URL="${ACCESS_URL:-http://localhost:8083}"
readonly AUDIT_URL="${AUDIT_URL:-http://localhost:8084}"
readonly TOKEN_ENDPOINT="${KEYCLOAK_URL}/realms/secure-fintech/protocol/openid-connect/token"
readonly E2E_CLIENT_ID="${E2E_CLIENT_ID:-platform-e2e}"

require_command() {
  if ! command -v "$1" >/dev/null 2>&1; then
    printf 'Required command is missing: %s\n' "$1" >&2
    exit 1
  fi
}

json_field() {
  local payload="$1"
  local path="$2"
  python3 -c '
import json
import sys

value = json.load(sys.stdin)
for segment in sys.argv[1].split("."):
    value = value[segment]
print(value)
' "$path" <<<"$payload"
}

assert_equal() {
  local actual="$1"
  local expected="$2"
  local description="$3"
  if [[ "$actual" != "$expected" ]]; then
    printf '%s: expected %s, received %s\n' \
      "$description" "$expected" "$actual" >&2
    exit 1
  fi
}

access_token() {
  local username="$1"
  local password="$2"
  local response
  response="$(curl --fail-with-body --silent --show-error \
    --request POST "$TOKEN_ENDPOINT" \
    --data-urlencode grant_type=password \
    --data-urlencode client_id="$E2E_CLIENT_ID" \
    --data-urlencode username="$username" \
    --data-urlencode password="$password")"
  json_field "$response" access_token
}

jwt_subject() {
  python3 -c '
import base64
import json
import sys

payload = sys.argv[1].split(".")[1]
payload += "=" * (-len(payload) % 4)
print(json.loads(base64.urlsafe_b64decode(payload))["sub"])
' "$1"
}

authorized_get() {
  local token="$1"
  local url="$2"
  curl --fail-with-body --silent --show-error \
    --header "Authorization: Bearer ${token}" \
    "$url"
}

authorized_post() {
  local token="$1"
  local url="$2"
  local payload="$3"
  curl --fail-with-body --silent --show-error \
    --request POST \
    --header "Authorization: Bearer ${token}" \
    --header "Content-Type: application/json" \
    --data "$payload" \
    "$url"
}

find_assignment_id() {
  local payload="$1"
  local request_id="$2"
  python3 -c '
import json
import sys

document = json.load(sys.stdin)
request_id = sys.argv[1]
for assignment in document["items"]:
    if assignment["requestId"] == request_id:
        print(assignment["assignmentId"])
        break
else:
    raise SystemExit(f"No active assignment found for request {request_id}")
' "$request_id" <<<"$payload"
}

audit_contains_business_flow() {
  python3 -c '
import json
import sys

required = {
    "ACCESS_REQUEST_CREATED",
    "ACCESS_REQUEST_APPROVAL_RECORDED",
    "ACCESS_GRANTED",
    "ACCESS_REVOKED",
}
actions = {event["action"] for event in json.load(sys.stdin)["items"]}
raise SystemExit(0 if required <= actions else 1)
'
}

for command in curl python3; do
  require_command "$command"
done

printf 'Obtaining role-specific Keycloak tokens\n'
requester_token="$(access_token requester requester)"
manager_token="$(access_token manager manager)"
security_token="$(access_token security security)"
requester_id="$(jwt_subject "$requester_token")"

printf 'Checking that audit data is denied to a requester\n'
requester_audit_status="$(curl --silent --output /dev/null \
  --write-out '%{http_code}' \
  --header "Authorization: Bearer ${requester_token}" \
  "${AUDIT_URL}/api/v1/audit-events")"
assert_equal "$requester_audit_status" 403 "Audit authorization boundary"

correlation_id="release-e2e-$(date +%s)-${RANDOM}"
request_payload="$(printf \
  '{"correlationId":"%s","targetUserId":"%s","targetApplication":"PAYMENTS_CORE","requestedEntitlement":"PAYMENT_INITIATOR","requestedDurationDays":30}' \
  "$correlation_id" "$requester_id")"

printf 'Submitting a medium-risk access request\n'
request_response="$(authorized_post \
  "$requester_token" \
  "${ACCESS_URL}/api/v1/access-requests" \
  "$request_payload")"
request_id="$(json_field "$request_response" requestId)"
assert_equal "$(json_field "$request_response" status)" PENDING \
  "Access request status"
assert_equal "$(json_field "$request_response" policyDecision.decision)" \
  REQUIRES_APPROVAL "Policy decision"

printf 'Approving the request as an independent manager\n'
approval_response="$(authorized_post \
  "$manager_token" \
  "${ACCESS_URL}/api/v1/access-requests/${request_id}/approvals" \
  '{"approvalRole":"MANAGER","decision":"APPROVE","comment":"Release-readiness verification"}')"
assert_equal "$(json_field "$approval_response" requestStatus)" APPROVED \
  "Approved request status"

printf 'Locating the granted assignment\n'
assignments_response="$(authorized_get \
  "$security_token" \
  "${ACCESS_URL}/api/v1/access-assignments?status=ACTIVE&page=0&size=100")"
assignment_id="$(find_assignment_id "$assignments_response" "$request_id")"

printf 'Revoking the assignment as a security officer\n'
revocation_response="$(authorized_post \
  "$security_token" \
  "${ACCESS_URL}/api/v1/access-assignments/${assignment_id}/revocations" \
  '{"reason":"Release-readiness end-to-end verification"}')"
assert_equal "$(json_field "$revocation_response" status)" REVOKED \
  "Assignment status"

printf 'Waiting for the transactional outbox and Kafka audit delivery\n'
audit_response=''
for attempt in $(seq 1 45); do
  audit_response="$(curl --fail-with-body --silent --show-error --get \
    --header "Authorization: Bearer ${security_token}" \
    --data-urlencode "correlationId=${correlation_id}" \
    --data-urlencode page=0 \
    --data-urlencode size=50 \
    "${AUDIT_URL}/api/v1/audit-events")"
  if audit_contains_business_flow <<<"$audit_response"; then
    break
  fi
  if [[ "$attempt" -eq 45 ]]; then
    printf 'Timed out waiting for all business-flow audit events\n' >&2
    exit 1
  fi
  sleep 2
done

printf 'Verifying the tamper-evident audit chain\n'
integrity_response="$(authorized_post \
  "$security_token" \
  "${AUDIT_URL}/api/v1/audit-integrity/verifications" \
  '{}')"
assert_equal "$(json_field "$integrity_response" status)" VALID \
  "Audit integrity status"

printf '\nEnd-to-end business flow is valid.\n'
printf 'Request:    %s\n' "$request_id"
printf 'Assignment: %s\n' "$assignment_id"
printf 'Correlation: %s\n' "$correlation_id"
