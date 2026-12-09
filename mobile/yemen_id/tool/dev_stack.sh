#!/usr/bin/env bash
# Runs a local Motabiq backend for the app (dev profile, MOI stood in by tool/moi_stub.py).
#
#   mobile/yemen_id/tool/dev_stack.sh        # then: flutter run (iOS simulator)
#
# Needs: the local MySQL from the repo's docker-compose (root / 12345678 on :3306) and a
# built backend jar (./mvnw -DskipTests package). Uses its own database, yemen_cid_dev,
# so the usual dev database is untouched. Ctrl-C stops both processes.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
JAR="$(ls "$ROOT"/target/authentication-middleware-*.jar | head -1)"

python3 "$(dirname "$0")/moi_stub.py" &
STUB=$!
trap 'kill $STUB 2>/dev/null' EXIT

# NFIQ 2 sidecar URL points nowhere on purpose (:8090 is often taken locally).
PLATFORM_NFIQ2_URL=http://localhost:8097 java -jar "$JAR" \
  --spring.profiles.active=dev \
  --platform.connectors.yemen-id.mode=wiremock \
  --platform.cid.enrollment.max-starts-per-ip-per-hour=1000 \
  --platform.cid.enrollment.max-starts-per-number-per-day=1000 \
  "--spring.datasource.url=jdbc:mysql://localhost:3306/yemen_cid_dev?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8"
