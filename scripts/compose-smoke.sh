#!/usr/bin/env bash
set -euo pipefail

base_url="${SPECLAB_SMOKE_URL:-http://localhost:8081}"
username="${SPECLAB_SMOKE_ADMIN_USERNAME:-${SPECLAB_BOOTSTRAP_ADMIN_USERNAME:-smoke-admin}}"
password="${SPECLAB_SMOKE_ADMIN_PASSWORD:-${SPECLAB_BOOTSTRAP_ADMIN_PASSWORD:-smoke-password-123}}"
tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT
cookies="$tmp_dir/cookies.txt"
project_key="SMOKE$(date +%s)${RANDOM}"

request() {
  local expected="$1" method="$2" path="$3" body_file="${4:-}"; shift 3
  if [[ $# -gt 0 && "$1" != -* ]]; then shift; fi
  local args=(-sS -o "$tmp_dir/body" -w '%{http_code}' -b "$cookies" -c "$cookies" -X "$method" "$base_url$path" "$@")
  if [[ -n "$body_file" ]]; then args+=(-H 'Content-Type: application/json' --data-binary "@$body_file"); fi
  local actual
  actual="$(curl "${args[@]}")"
  if [[ "$actual" != "$expected" ]]; then
    echo "Expected HTTP $expected for $method $path, got $actual" >&2
    cat "$tmp_dir/body" >&2
    return 1
  fi
}

csrf_token() {
  awk '$6 == "XSRF-TOKEN" { token=$7 } END { print token }' "$cookies"
}

request 200 GET /api/auth/status
jq -e '.accountsExist == true' "$tmp_dir/body" >/dev/null

# The API must reject unauthenticated access before a session is established.
request 401 GET /api/projects

token="$(csrf_token)"
[[ -n "$token" ]] || { echo 'Missing initial CSRF cookie' >&2; exit 1; }
jq -n --arg username "$username" --arg password "$password" '{username:$username,password:$password}' > "$tmp_dir/login.json"
request 200 POST /api/auth/login "$tmp_dir/login.json" -H "X-XSRF-TOKEN: $token"
jq -e --arg username "$username" '.username == $username and .admin == true' "$tmp_dir/body" >/dev/null

# A state-changing request must be protected by CSRF and succeed with the rotated token.
jq -n --arg key "$project_key" '{key:$key,name:"Compose smoke project",description:"Ephemeral CI smoke test",defaultWorkflowTemplate:"standard"}' > "$tmp_dir/project.json"
request 403 POST /api/projects "$tmp_dir/project.json"
token="$(csrf_token)"
[[ -n "$token" ]] || { echo 'Missing rotated CSRF cookie after login' >&2; exit 1; }
request 201 POST /api/projects "$tmp_dir/project.json" -H "X-XSRF-TOKEN: $token"
jq -e --arg key "$project_key" '.key == $key and .name == "Compose smoke project"' "$tmp_dir/body" >/dev/null

request 200 GET /api/projects
jq -e --arg key "$project_key" 'any(.[]; .key == $key)' "$tmp_dir/body" >/dev/null
echo 'Compose smoke passed: readiness, bootstrap login, auth, CSRF, create and read project.'
