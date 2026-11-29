#!/usr/bin/env bash
set -euo pipefail

KC_URL="${KEYCLOAK_URL:-http://localhost:8081}"
ADMIN_USER="${KEYCLOAK_ADMIN:-admin}"
ADMIN_PASS="${KEYCLOAK_ADMIN_PASSWORD:-admin}"

echo "Fetching Keycloak admin token..."
ADMIN_TOKEN=$(curl -sf -X POST "${KC_URL}/realms/master/protocol/openid-connect/token" \
  -d "grant_type=password" \
  -d "client_id=admin-cli" \
  -d "username=${ADMIN_USER}" \
  -d "password=${ADMIN_PASS}" | jq -r '.access_token')

if [ -z "$ADMIN_TOKEN" ] || [ "$ADMIN_TOKEN" = "null" ]; then
  echo "Error: Failed to authenticate with Keycloak at ${KC_URL}" >&2
  exit 1
fi

echo "Ensuring realm 'gurukul' exists..."
if ! curl -sf "${KC_URL}/realms/gurukul/.well-known/openid-configuration" >/dev/null 2>&1; then
  curl -sf -X POST "${KC_URL}/admin/realms" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d '{"realm":"gurukul","enabled":true,"displayName":"Gurukul Tutor"}' >/dev/null
fi

# Enable unmanaged user attributes so company_id can be stored & mapped
PROFILE=$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" "${KC_URL}/admin/realms/gurukul/users/profile" \
  | jq '.unmanagedAttributePolicy = "ENABLED"')
curl -sf -X PUT "${KC_URL}/admin/realms/gurukul/users/profile" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "${PROFILE}" >/dev/null

echo "Ensuring realm roles exist..."
for ROLE in GURUKUL_ADMIN ADMIN ASSOCIATE TEACHER STUDENT TEMP; do
  curl -sf -X POST "${KC_URL}/admin/realms/gurukul/roles" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d "{\"name\":\"${ROLE}\"}" >/dev/null 2>&1 || true
done

echo "Ensuring public client 'gurukul-ui' exists..."
UI_CLIENT_PAYLOAD='{
  "clientId": "gurukul-ui",
  "enabled": true,
  "publicClient": true,
  "directAccessGrantsEnabled": true,
  "standardFlowEnabled": true,
  "redirectUris": ["http://localhost:3000/*"],
  "webOrigins": ["http://localhost:3000", "+"],
  "protocolMappers": [
    {
      "name": "company_id",
      "protocol": "openid-connect",
      "protocolMapper": "oidc-usermodel-attribute-mapper",
      "consentRequired": false,
      "config": {
        "user.attribute": "company_id",
        "claim.name": "company_id",
        "jsonType.label": "long",
        "id.token.claim": "true",
        "access.token.claim": "true",
        "userinfo.token.claim": "true"
      }
    }
  ]
}'
curl -sf -X POST "${KC_URL}/admin/realms/gurukul/clients" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "${UI_CLIENT_PAYLOAD}" >/dev/null 2>&1 || true

echo "Ensuring confidential client 'quiz-service' exists..."
QUIZ_CLIENT_PAYLOAD='{
  "clientId": "quiz-service",
  "enabled": true,
  "publicClient": false,
  "secret": "gurukul-quiz-service-secret-change-me",
  "serviceAccountsEnabled": true,
  "directAccessGrantsEnabled": true,
  "standardFlowEnabled": true,
  "redirectUris": ["http://localhost:8043/*"],
  "protocolMappers": [
    {
      "name": "company_id",
      "protocol": "openid-connect",
      "protocolMapper": "oidc-usermodel-attribute-mapper",
      "consentRequired": false,
      "config": {
        "user.attribute": "company_id",
        "claim.name": "company_id",
        "jsonType.label": "long",
        "id.token.claim": "true",
        "access.token.claim": "true",
        "userinfo.token.claim": "true"
      }
    }
  ]
}'
curl -sf -X POST "${KC_URL}/admin/realms/gurukul/clients" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "${QUIZ_CLIENT_PAYLOAD}" >/dev/null 2>&1 || true

echo "Ensuring default Gurukul Admin user 'sateesh' (password: admin123)..."
USER_ID=$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  "${KC_URL}/admin/realms/gurukul/users?username=sateesh" | jq -r '.[0].id // empty')

if [ -z "$USER_ID" ]; then
  curl -sf -X POST "${KC_URL}/admin/realms/gurukul/users" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d '{
      "username": "sateesh",
      "enabled": true,
      "email": "sateesh@gurukul.com",
      "firstName": "Sateesh",
      "lastName": "Kumar",
      "emailVerified": true,
      "attributes": {"company_id": ["1"]},
      "credentials": [{"type": "password", "value": "admin123", "temporary": false}]
    }' >/dev/null
  USER_ID=$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    "${KC_URL}/admin/realms/gurukul/users?username=sateesh" | jq -r '.[0].id // empty')
else
  curl -sf -X PUT "${KC_URL}/admin/realms/gurukul/users/${USER_ID}/reset-password" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d '{"type":"password","value":"admin123","temporary":false}' >/dev/null
fi

ROLES=$(curl -sf -H "Authorization: Bearer ${ADMIN_TOKEN}" "${KC_URL}/admin/realms/gurukul/roles" \
  | jq '[.[] | select(.name == "ADMIN" or .name == "GURUKUL_ADMIN")]')
curl -sf -X POST "${KC_URL}/admin/realms/gurukul/users/${USER_ID}/role-mappings/realm" \
  -H "Authorization: Bearer ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "${ROLES}" >/dev/null

echo "Keycloak 'gurukul' realm and user 'sateesh' (admin123) are ready."
