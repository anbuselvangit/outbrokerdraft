#!/usr/bin/env bash
set -euo pipefail

DB_PROFILE="${1:-postgres-local}"
case "$DB_PROFILE" in
  postgres-local|default|mysql|sqlserver) ;;
  *)
    echo "Usage: $0 [postgres-local|default|mysql|sqlserver]" >&2
    exit 1
    ;;
esac

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/outbroker-backend"
WEB_DIR="$REPO_ROOT/outbroker-admin-web"
ENV_FILE="$BACKEND_DIR/.env"

echo "=== OUTBROKER Local Full-Stack Launcher ==="
echo "Selected DB profile: $DB_PROFILE"

for tool in java mvn node npm; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "Error: Required tool '$tool' not found on PATH. Install JDK 21, Maven 3.9+, and Node 20+." >&2
    exit 1
  fi
done

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Error: Missing $ENV_FILE. Copy outbroker-backend/.env.example to outbroker-backend/.env and configure credentials." >&2
  exit 1
fi

# Safely load key=value pairs without printing secrets
set -a
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

if [[ "$DB_PROFILE" == "default" ]]; then
  export SPRING_PROFILES_ACTIVE="dev"
else
  export SPRING_PROFILES_ACTIVE="$DB_PROFILE"
fi

for req in DB_PASSWORD OUTBROKER_ADMIN_EMAIL OUTBROKER_ADMIN_PASSWORD; do
  if [[ -z "${!req:-}" ]]; then
    echo "Error: Required environment variable '$req' is empty in outbroker-backend/.env." >&2
    exit 1
  fi
done

if [[ ! -d "$WEB_DIR/node_modules" ]]; then
  echo "Installing React Admin Web dependencies..."
  (cd "$WEB_DIR" && npm ci)
fi

cleanup() {
  echo ""
  echo "Stopping OUTBROKER local services..."
  [[ -n "${BACKEND_PID:-}" ]] && kill "$BACKEND_PID" 2>/dev/null || true
  [[ -n "${WEB_PID:-}" ]] && kill "$WEB_PID" 2>/dev/null || true
}
trap cleanup EXIT INT TERM

echo "Starting Spring Boot Backend (SPRING_PROFILES_ACTIVE=$SPRING_PROFILES_ACTIVE) on http://localhost:8080 ..."
(cd "$BACKEND_DIR" && mvn spring-boot:run) &
BACKEND_PID=$!

echo "Starting React Admin Web Dashboard on http://localhost:5173 ..."
(cd "$WEB_DIR" && npm run dev) &
WEB_PID=$!

echo ""
echo "OUTBROKER local services running:"
echo "  Backend API Health : http://localhost:8080/api/v1/health"
echo "  Admin Web Dashboard: http://localhost:5173"
echo "  Android Emulator   : http://10.0.2.2:8080/api/v1/"
echo "Press Ctrl+C to stop both services."

wait "$BACKEND_PID" "$WEB_PID"
