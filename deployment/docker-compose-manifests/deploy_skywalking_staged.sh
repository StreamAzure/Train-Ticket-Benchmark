#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

COMPOSE_1="${SCRIPT_DIR}/docker-compose-skywalking-1.yml"
COMPOSE_2="${SCRIPT_DIR}/docker-compose-skywalking-2.yml"
COMPOSE_3="${SCRIPT_DIR}/docker-compose-skywalking-3.yml"

EXTRA_COMPOSE="${1:-}"
EXTRA_ARGS=()
if [ -n "${EXTRA_COMPOSE}" ]; then
  if [[ "${EXTRA_COMPOSE}" != /* ]]; then
    EXTRA_COMPOSE="${PROJECT_ROOT}/${EXTRA_COMPOSE}"
  fi
  EXTRA_ARGS=(-f "${EXTRA_COMPOSE}")
fi

wait_http() {
  local url="$1"
  local max_wait_s="$2"
  local sleep_s="${3:-2}"
  local end_time=$((SECONDS + max_wait_s))

  while [ $SECONDS -lt $end_time ]; do
    local code
    code="$(curl -s -o /dev/null -w '%{http_code}' "${url}" || true)"
    if [[ "${code}" =~ ^2|^3 ]]; then
      return 0
    fi
    sleep "${sleep_s}"
  done
  return 1
}

cd "${PROJECT_ROOT}"

docker compose -f "${COMPOSE_1}" up -d
wait_http "http://localhost:8848/nacos/" 240 2
wait_http "http://localhost:8090/" 240 2

docker compose -f "${COMPOSE_2}" "${EXTRA_ARGS[@]}" up -d --remove-orphans
wait_http "http://localhost:8080/api/v1/verifycode/generate" 300 2

docker compose -f "${COMPOSE_3}" up -d
wait_http "http://localhost:8080/client_login.html" 300 2
