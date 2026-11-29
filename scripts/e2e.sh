#!/usr/bin/env bash
# Starts everything the end-to-end suite needs and runs it:
#   services on PostgreSQL (dev profile) + Stripe test double + storefront (backend/web-service).
# Requires PostgreSQL reachable at localhost:5432 and a .env (scripts/gen-env.sh).
#   scripts/e2e.sh [--build] [-- <extra playwright args>]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="$ROOT/.run"; mkdir -p "$RUN/logs"
BUILD=""; [ "${1:-}" = "--build" ] && { BUILD="--build"; shift; }
[ "${1:-}" = "--" ] && shift

cleanup() {
  [ -f "$RUN/stripe-stub.pid" ] && kill "$(cat "$RUN/stripe-stub.pid")" 2>/dev/null || true
  [ -f "$RUN/frontend.pid" ] && kill "$(cat "$RUN/frontend.pid")" 2>/dev/null || true
  rm -f "$RUN/stripe-stub.pid" "$RUN/frontend.pid"
  "$ROOT/scripts/dev-stack.sh" stop >/dev/null || true
}
trap cleanup EXIT
cleanup

STRIPE_WEBHOOK_SECRET=whsec_e2e-webhook-secret nohup node "$ROOT/e2e/stripe-stub/server.mjs" > "$RUN/logs/stripe-stub.log" 2>&1 < /dev/null &
echo $! > "$RUN/stripe-stub.pid"

"$ROOT/scripts/dev-stack.sh" start $BUILD --env "$ROOT/e2e/stack.env"

cd "$ROOT/backend/web-service"
ls target/web-service-*.jar >/dev/null 2>&1 && [ -z "$BUILD" ] || mvn -B -q -DskipTests package
PORT=5173 GATEWAY_URL=http://localhost:8080 SHOW_DEMO_ACCOUNTS=true \
  nohup java -jar "$(ls target/web-service-*.jar | head -n 1)" > "$RUN/logs/frontend.log" 2>&1 < /dev/null &
echo $! > "$RUN/frontend.pid"
for _ in $(seq 1 60); do curl -s -o /dev/null http://localhost:5173/ && break; sleep 1; done

cd "$ROOT/e2e"
[ -d node_modules/playwright ] || npm install
npx playwright test "$@"
