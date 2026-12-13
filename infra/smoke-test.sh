#!/usr/bin/env bash
set -euo pipefail

PASS=0
FAIL=0

ok()   { echo "  [PASS] $1"; PASS=$((PASS + 1)); }
fail() { echo "  [FAIL] $1"; FAIL=$((FAIL + 1)); }

echo "=== 1. Infrastructure Containers ==="
docker compose -f infra/docker-compose.yml ps

echo ""
echo "=== 2. PostgreSQL Check (authdb / authuser) ==="
if docker exec gurukul-postgres-service pg_isready -U authuser -d authdb >/dev/null 2>&1 \
   && docker exec gurukul-postgres-service psql -U authuser -d authdb -tAc "SELECT 1;" | grep -q "1"; then
  ok "PostgreSQL authdb reachable by authuser"
else
  fail "PostgreSQL authdb check failed"
fi

echo ""
echo "=== 3. MongoDB Per-Service User & Isolation Check ==="
if docker exec gurukul-mongodb-service mongosh "mongodb://courseuser:coursepass@localhost:27017/coursedb?authSource=coursedb" --quiet --eval "db.runCommand({ ping: 1 }).ok" | grep -q "1"; then
  ok "courseuser authenticated to coursedb"
else
  fail "courseuser failed to authenticate to coursedb"
fi

if docker exec gurukul-mongodb-service mongosh "mongodb://subscriptionuser:subscriptionpass@localhost:27017/subscriptiondb?authSource=subscriptiondb" --quiet --eval "db.runCommand({ ping: 1 }).ok" | grep -q "1"; then
  ok "subscriptionuser authenticated to subscriptiondb"
else
  fail "subscriptionuser failed to authenticate to subscriptiondb"
fi

if docker exec gurukul-mongodb-service mongosh "mongodb://quizuser:quizpass@localhost:27017/quizdb?authSource=quizdb" --quiet --eval "db.runCommand({ ping: 1 }).ok" | grep -q "1"; then
  ok "quizuser authenticated to quizdb"
else
  fail "quizuser failed to authenticate to quizdb"
fi

if docker exec gurukul-mongodb-service mongosh "mongodb://resourceuser:resourcepass@localhost:27017/resourcedb?authSource=resourcedb" --quiet --eval "db.runCommand({ ping: 1 }).ok" | grep -q "1"; then
  ok "resourceuser authenticated to resourcedb"
else
  fail "resourceuser failed to authenticate to resourcedb"
fi

# Cross-DB isolation check
if docker exec gurukul-mongodb-service mongosh "mongodb://courseuser:coursepass@localhost:27017/subscriptiondb?authSource=coursedb" --quiet --eval "db.getCollectionNames()" >/dev/null 2>&1; then
  fail "courseuser should NOT have access to subscriptiondb"
else
  ok "courseuser isolated from subscriptiondb"
fi

if docker exec gurukul-mongodb-service mongosh "mongodb://subscriptionuser:subscriptionpass@localhost:27017/coursedb?authSource=subscriptiondb" --quiet --eval "db.getCollectionNames()" >/dev/null 2>&1; then
  fail "subscriptionuser should NOT have access to coursedb"
else
  ok "subscriptionuser isolated from coursedb"
fi

if docker exec gurukul-mongodb-service mongosh "mongodb://quizuser:quizpass@localhost:27017/coursedb?authSource=quizdb" --quiet --eval "db.getCollectionNames()" >/dev/null 2>&1; then
  fail "quizuser should NOT have access to coursedb"
else
  ok "quizuser isolated from coursedb"
fi

echo ""
echo "=== 4. Keycloak OIDC Check ==="
if curl -sf "http://localhost:8081/realms/master/.well-known/openid-configuration" | grep -q '"jwks_uri"'; then
  ok "Keycloak OIDC discovery healthy on :8081"
else
  fail "Keycloak OIDC discovery failed on :8081"
fi

echo ""
echo "=== 4b. RabbitMQ Broker Check ==="
if docker exec gurukul-rabbitmq-service rabbitmq-diagnostics -q ping >/dev/null 2>&1; then
  ok "RabbitMQ broker healthy on :5672"
else
  fail "RabbitMQ broker ping failed"
fi

echo ""
echo "=== 4c. Search, Object Storage & Whiteboard Checks ==="
if curl -sf "http://localhost:7700/health" | grep -q '"available"'; then
  ok "Meilisearch healthy on :7700"
else
  fail "Meilisearch check failed on :7700"
fi
if curl -sf "http://localhost:9000/minio/health/live" >/dev/null 2>&1; then
  ok "MinIO S3 healthy on :9000"
else
  fail "MinIO S3 check failed on :9000"
fi
if curl -sf "http://localhost:8085/" >/dev/null 2>&1; then
  ok "WBO Whiteboard reachable on :8085"
else
  fail "WBO Whiteboard check failed on :8085"
fi

echo ""
echo "=== 5. Microservice Actuator Health Smoke Checks ==="
check_service() {
  local name="$1"
  local port="$2"
  local url="http://localhost:${port}/actuator/health"
  local body
  if body=$(curl -sf "$url" 2>/dev/null) && echo "$body" | grep -q '"status":"UP"'; then
    ok "$name is UP on :$port"
  else
    echo "  [SKIP] $name not running on :$port (start with: make ${name}-up)"
  fi
}

check_service "registry-service" 8761
check_service "gatway-service" 8080
check_service "auth-service" 8040
check_service "course-service" 8041
check_service "subscription-service" 8042
check_service "quiz-service" 8043
check_service "resource-service" 8044

if ui_body=$(curl -sf "http://localhost:3000/health" 2>/dev/null) && echo "$ui_body" | grep -q '"status":"UP"'; then
  ok "gurukul-ui is UP on :3000"
else
  echo "  [SKIP] gurukul-ui not running on :3000 (start with: make ui-up)"
fi

echo ""
echo "=== Summary: $PASS passed, $FAIL failed ==="
[ "$FAIL" -eq 0 ]
