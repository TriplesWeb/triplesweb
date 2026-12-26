#!/usr/bin/env bash
# Replace the production app on the Pi. MariaDB and uploads stay in place.
set -euo pipefail
: "${IMAGE:?IMAGE is required}"
: "${MIGRATIONS_TREE:?MIGRATIONS_TREE is required}"
: "${APP_PORT:?APP_PORT is required}"
export IMAGE APP_PORT COMPOSE_REMOVE_ORPHANS=false
READY_TIMEOUT_SECONDS="${APP_READY_TIMEOUT_SECONDS:-720}"
STOP_TIMEOUT_SECONDS="${APP_STOP_TIMEOUT_SECONDS:-600}"
LOCK=/tmp/triplesweb-docker-deploy.lock
MIGRATION_FILE=.deploy-migration-tree
BASE_URL="http://127.0.0.1:$APP_PORT"
COMPOSE=(docker compose -f docker-compose.yml)

source "$(dirname "${BASH_SOURCE[0]}")/deploy-pi-image-retention.sh"

log() { printf '[deploy] %s\n' "$*" >&2; }
warn() { printf '::warning::[deploy] %s\n' "$*"; }
fail() { log "ERROR: $*"; exit 1; }
running_image() { docker inspect -f '{{.Config.Image}}' "$1"; }

warn_if_alchemy_key_missing() {
  local container="$1"
  if ! docker inspect -f '{{range .Config.Env}}{{if eq (index (split . "=") 0) "ALCHEMY_API_KEY"}}{{println .}}{{end}}{{end}}' "$container" 2>/dev/null |
    python3 -c 'import sys; vals = [line.rstrip("\r\n").split("=", 1)[1].strip() for line in sys.stdin if line.startswith("ALCHEMY_API_KEY=")]; sys.exit(0 if vals and vals[-1] else 1)'; then
    warn "ALCHEMY_API_KEY is empty in the app container; new Objekt mints will queue until configured."
  fi
}

production_flags_enabled() {
  local flags
  flags="$(docker inspect -f '{{range .Config.Env}}{{ $key := index (split . "=") 0 }}{{if or (eq $key "OBJEKT_MINT_CHAIN_ENABLED") (eq $key "OBJEKT_MINT_CHAIN_ID") (eq $key "FLYWAY_ENABLED")}}{{println .}}{{end}}{{end}}' "$1" 2>/dev/null)" &&
    grep -Fxq 'OBJEKT_MINT_CHAIN_ENABLED=true' <<<"$flags" &&
    grep -Fxq 'OBJEKT_MINT_CHAIN_ID=8453' <<<"$flags" &&
    grep -Fxq 'FLYWAY_ENABLED=true' <<<"$flags"
}

healthy() {
  local timeout="$1" status pulse
  curl -fsS --connect-timeout 2 --max-time "$timeout" "$BASE_URL/actuator/health/readiness" >/dev/null 2>&1 &&
    status="$(curl -fsS --connect-timeout 2 --max-time "$timeout" -o /dev/null -w '%{http_code}' "$BASE_URL/" 2>/dev/null)" &&
    [[ "$status" == 200 ]] || return 1
  pulse="$(curl -fsS --connect-timeout 2 --max-time "$timeout" "$BASE_URL/cosmo/objekts/pulse" 2>/dev/null)" ||
    pulse="$(curl -fsS --connect-timeout 2 --max-time "$timeout" "$BASE_URL/cosmo/objekt/pulse")" || return 1
  # 이전 운영 이미지로 롤백할 때는 종전 pulse 경로를 사용할 수 있다.
  python3 -c 'import json, sys; sys.exit(json.load(sys.stdin).get("chainMints") is not True)' <<<"$pulse" 2>/dev/null
}

wait_until_healthy() {
  local deadline=$((SECONDS + READY_TIMEOUT_SECONDS)) remaining timeout
  while (( SECONDS < deadline )); do
    remaining=$((deadline - SECONDS))
    timeout=$((remaining < 5 ? remaining : 5))
    if healthy "$timeout"; then return 0; fi
    if (( SECONDS < deadline )); then sleep 2; fi
  done
  return 1
}

pull_image() {
  local attempt
  if docker image inspect "$IMAGE" >/dev/null 2>&1; then
    log "Target image is cached"
    return
  fi
  for attempt in 1 2 3 4 5; do
    if "${COMPOSE[@]}" pull app; then return 0; fi
    if (( attempt < 5 )); then sleep "$((attempt * 4))"; fi
  done
  fail "Image pull failed. The running app was left in place."
}

RUNTIME_ENV_KEYS=(
  IMAGE
  OBJEKT_MINT_CHAIN_ENABLED
  OBJEKT_MINT_CHAIN_ID
  OBJEKT_MINT_RPC_URL
  OBJEKT_MINT_CONTRACT
  OBJEKT_MINT_START_BLOCK
  OBJEKT_MINT_AUDIT_ENABLED
  OBJEKT_TRANSFERS_BASE_ENABLED
  OBJEKT_TRANSFERS_BASE_RPC_URL
  OBJEKT_TRANSFERS_BASE_START_BLOCK
  FLYWAY_ENABLED
)

stage_runtime_env() {
  local source_env="$1" staged_env="$2"
  python3 - "$source_env" "$staged_env" "${RUNTIME_ENV_KEYS[@]}" <<'PY'
import os
from pathlib import Path
import re
import sys

source = Path(sys.argv[1])
staged = Path(sys.argv[2])
keys = sys.argv[3:]
allowed = re.compile(rb"^[A-Za-z0-9:/._-]+$")

def split_lines(data):
    if not data:
        return []
    parts = data.split(b"\n")
    lines = [part + b"\n" for part in parts[:-1]]
    if parts[-1]:
        lines.append(parts[-1])
    return lines

original = source.read_bytes()
if not original.strip():
    print("::warning::[deploy] Skipping .env update because .env is empty")
    sys.exit(1)

settings = {}
for key in keys:
    if key not in os.environ:
        continue
    value = os.fsencode(os.environ[key])
    if not value:
        continue
    if not allowed.fullmatch(value):
        print(f"::warning::[deploy] Skipping .env persistence for {key}: unsupported characters in value")
        continue
    settings[key.encode()] = value

if not settings:
    sys.exit(1)

first_lf = original.find(b"\n")
newline = b"\r\n" if first_lf > 0 and original[first_lf - 1:first_lf] == b"\r" else b"\n"
prefixes = tuple(k + b"=" for k in settings)
kept = [line for line in split_lines(original) if not line.startswith(prefixes)]
if kept and not kept[-1].endswith(b"\n"):
    kept[-1] = kept[-1] + newline
updated = b"".join(kept) + b"".join(k + b"=" + v + newline for k, v in settings.items())
staged.write_bytes(updated)
PY
}

verify_staged_env() {
  local source_env="$1" staged_env="$2"
  python3 - "$source_env" "$staged_env" "${RUNTIME_ENV_KEYS[@]}" <<'PY'
import os
from pathlib import Path
import re
import sys

source = Path(sys.argv[1])
staged = Path(sys.argv[2])
keys = sys.argv[3:]
allowed = re.compile(rb"^[A-Za-z0-9:/._-]+$")

def split_lines(data):
    if not data:
        return []
    parts = data.split(b"\n")
    lines = [part + b"\n" for part in parts[:-1]]
    if parts[-1]:
        lines.append(parts[-1])
    return lines

original = source.read_bytes()
updated = staged.read_bytes()
if not original.strip() or not updated.strip():
    sys.exit(1)

active_keys = [
    key.encode()
    for key in keys
    if key in os.environ and os.environ[key] and allowed.fullmatch(os.fsencode(os.environ[key]))
]
if not active_keys:
    sys.exit(1)

first_lf = original.find(b"\n")
newline = b"\r\n" if first_lf > 0 and original[first_lf - 1:first_lf] == b"\r" else b"\n"
prefixes = tuple(k + b"=" for k in active_keys)
expected_kept = [line for line in split_lines(original) if not line.startswith(prefixes)]
if expected_kept and not expected_kept[-1].endswith(b"\n"):
    expected_kept[-1] = expected_kept[-1] + newline
actual_kept = [line for line in split_lines(updated) if not line.startswith(prefixes)]
sys.exit(0 if actual_kept == expected_kept else 1)
PY
}

persist_runtime_env() {
  local staged_env
  if [[ ! -s .env ]]; then
    warn "Skipping .env update because .env is empty"
    return 0
  fi
  staged_env="$(mktemp .env.deploy.XXXXXX)"
  if ! cp -p .env "$staged_env" || ! chmod u+w "$staged_env"; then
    rm -f "$staged_env"
    warn "Skipping .env update because a temporary copy could not be prepared"
    return 0
  fi
  if ! stage_runtime_env .env "$staged_env"; then
    rm -f "$staged_env"
    return 0
  fi
  if ! verify_staged_env .env "$staged_env"; then
    rm -f "$staged_env"
    warn "Skipping .env update because non-target lines changed unexpectedly"
    return 0
  fi
  chmod --reference=.env "$staged_env"
  mv -f "$staged_env" .env
}

record_success() {
  local staged_tree
  persist_runtime_env
  staged_tree="$(mktemp "${MIGRATION_FILE}.XXXXXX")"
  printf '%s\n' "$MIGRATIONS_TREE" > "$staged_tree"
  mv -f "$staged_tree" "$MIGRATION_FILE"
}

restore_previous() {
  local previous_image="$1" restored
  [[ -n "$previous_image" ]] || return 1
  IMAGE="$previous_image" "${COMPOSE[@]}" up -d --no-deps app &&
    restored="$("${COMPOSE[@]}" ps -q app)" && [[ -n "$restored" ]] &&
    production_flags_enabled "$restored" && wait_until_healthy
}

run_deploy() {
  [[ -f .env && -f docker-compose.yml ]] || fail "Compose and .env files must exist"
  command -v python3 >/dev/null || fail "Python 3 is required to verify the Objekt pulse"
  [[ "$READY_TIMEOUT_SECONDS" =~ ^[1-9][0-9]*$ && "$STOP_TIMEOUT_SECONDS" =~ ^[1-9][0-9]*$ ]] ||
    fail "Deployment timeouts must be positive integers"
  "${COMPOSE[@]}" config --quiet

  local db current previous_image="" previous_tree=""
  local candidate start
  db="$("${COMPOSE[@]}" ps -q mariadb)"
  [[ -n "$db" && "$(docker inspect -f '{{.State.Health.Status}}' "$db")" == healthy ]] ||
    fail "MariaDB is not healthy. The running app was left in place."
  current="$("${COMPOSE[@]}" ps -q app)"
  if [[ -n "$current" ]]; then
    previous_image="$(running_image "$current")"
  fi

  if [[ -f "$MIGRATION_FILE" ]]; then
    previous_tree="$(cat "$MIGRATION_FILE")"

  fi
  if [[ -n "$current" && "$previous_image" == "$IMAGE" && "$previous_tree" == "$MIGRATIONS_TREE" ]] &&
    production_flags_enabled "$current" && healthy 5; then
    log "Already healthy on $IMAGE"
    return
  fi

  pull_image
  mkdir -p -m 0750 logs || fail "Could not prepare the app log directory. The running app was left in place."
  start="$SECONDS"
  if [[ -n "$current" ]]; then
    "${COMPOSE[@]}" stop -t "$STOP_TIMEOUT_SECONDS" app
  fi

  log "Starting $IMAGE on port $APP_PORT"
  if "${COMPOSE[@]}" up -d --no-deps --force-recreate app &&
    candidate="$("${COMPOSE[@]}" ps -q app)" && [[ -n "$candidate" ]] &&
    [[ "$(running_image "$candidate")" == "$IMAGE" ]] &&
    production_flags_enabled "$candidate" && wait_until_healthy; then
    record_success
    warn_if_alchemy_key_missing "$candidate"
    log "Deployment healthy after $((SECONDS - start))s"
    cleanup_after_deploy "$previous_image"
    return
  fi

  "${COMPOSE[@]}" logs --tail=120 app >&2 || true
  "${COMPOSE[@]}" stop -t 10 app || fail "Could not stop the failed app. Inspect the app and database before recovery."
  if [[ "$previous_tree" == "$MIGRATIONS_TREE" && "$previous_image" != "$IMAGE" ]] &&
    restore_previous "$previous_image"; then
    fail "New app failed. The previous app is serving again."
  fi
  fail "New app failed. No healthy rollback was verified. Check Flyway and the app logs before recovery."
}

exec 9>"$LOCK"
flock -w 900 9 || fail "Another production deployment holds the lock"
run_deploy
