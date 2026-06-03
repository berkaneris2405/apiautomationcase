#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# run.sh  —  Start the SUT via Docker Compose, then execute the test suite.
# Usage:
#   ./run.sh            (starts Docker, runs tests, keeps containers up)
#   ./run.sh --down     (starts Docker, runs tests, then stops containers)
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TEAR_DOWN=false
MAX_RETRIES=40

for arg in "$@"; do
  [[ "$arg" == "--down" ]] && TEAR_DOWN=true
done

echo ""
echo "========================================================"
echo "  MEAtec API Test Runner"
echo "========================================================"

cd "$SCRIPT_DIR"

# ── Step 1: Tear down any existing containers (clean slate) ──────────────────
echo ""
echo "[1/4] Stopping any existing containers (clean slate)..."
docker compose down --volumes 2>/dev/null || true
echo "  Done."

# ── Step 2: Start containers fresh ───────────────────────────────────────────
echo ""
echo "[2/4] Starting Docker Compose services..."
docker compose up -d --build

# ── Step 3: Wait for BOTH MongoDB (27017) AND API (8080) ─────────────────────
echo ""
echo "[3/4] Waiting for services to be ready..."

# Wait for MongoDB port 27017
echo "  Waiting for MongoDB on port 27017..."
RETRY_COUNT=0
until nc -z localhost 27017 2>/dev/null; do
  RETRY_COUNT=$((RETRY_COUNT + 1))
  if [ "$RETRY_COUNT" -ge "$MAX_RETRIES" ]; then
    echo "ERROR: MongoDB did not become ready. Check: docker compose logs mongo"
    exit 1
  fi
  echo "  MongoDB not ready yet... ($RETRY_COUNT/$MAX_RETRIES)"
  sleep 3
done
echo "  MongoDB is ready."

# Wait for API on port 8080
echo "  Waiting for API on http://localhost:8080 ..."
RETRY_COUNT=0
until curl -sf http://localhost:8080/ > /dev/null 2>&1; do
  RETRY_COUNT=$((RETRY_COUNT + 1))
  if [ "$RETRY_COUNT" -ge "$MAX_RETRIES" ]; then
    echo "ERROR: API did not become ready. Check: docker compose logs app"
    exit 1
  fi
  echo "  API not ready yet... ($RETRY_COUNT/$MAX_RETRIES)"
  sleep 3
done
echo "  API is ready."

# ── Step 4: Run Maven tests ───────────────────────────────────────────────────
echo ""
echo "[4/4] Running test suite..."
echo ""
mvn test -f "$SCRIPT_DIR/pom.xml"
TEST_EXIT_CODE=$?

# ── Optional teardown ─────────────────────────────────────────────────────────
if [ "$TEAR_DOWN" = true ]; then
  echo ""
  echo "Stopping and removing containers..."
  docker compose down --volumes
fi

echo ""
echo "========================================================"
echo "  Done. Exit code: $TEST_EXIT_CODE"
echo "========================================================"
exit $TEST_EXIT_CODE
