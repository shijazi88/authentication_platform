#!/usr/bin/env bash
# Runs a local Motabiq backend for the app (dev profile, MOI stood in by tool/moi_stub.py).
#
#   BACKEND_DIR=~/work/authentication_platform tool/dev_stack.sh     # then: flutter run
#
# Needs: a checkout of the backend (BACKEND_DIR) with a built jar (./mvnw -DskipTests package)
# and its local MySQL (the backend's docker-compose / dev profile). Uses its own database,
# yemen_cid_dev, so the usual dev database is untouched. Ctrl-C stops both processes.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
# Default: the app inside the backend repo at mobile/yemen_id.
BACKEND_DIR="${BACKEND_DIR:-$HERE/../../..}"
JAR="$(ls "$BACKEND_DIR"/target/authentication-middleware-*.jar 2>/dev/null | head -1 || true)"
if [ -z "$JAR" ]; then
  echo "No backend jar under $BACKEND_DIR/target — set BACKEND_DIR and run ./mvnw -DskipTests package there." >&2
  exit 1
fi

python3 "$HERE/moi_stub.py" &
STUB=$!
trap 'kill $STUB 2>/dev/null' EXIT

# NFIQ 2 sidecar URL points nowhere on purpose (:8090 is often taken locally).
PLATFORM_NFIQ2_URL=http://localhost:8097 java -jar "$JAR" \
  --spring.profiles.active=dev \
  --platform.connectors.yemen-id.mode=wiremock \
  --platform.cid.enrollment.max-starts-per-ip-per-hour=1000 \
  --platform.cid.enrollment.max-starts-per-number-per-day=1000 \
  "--spring.datasource.url=jdbc:mysql://localhost:3306/yemen_cid_dev?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8"
