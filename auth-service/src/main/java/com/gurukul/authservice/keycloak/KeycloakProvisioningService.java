package com.gurukul.authservice.keycloak;

import com.gurukul.authservice.user.Access;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.*;

/**
 * Synchronizes user lifecycle (create, update, delete, company_id attribute, and realm roles)
 * from auth-service to Keycloak via the Keycloak Admin REST API.
 */
@Slf4j
@Service
public class KeycloakProvisioningService {

    private static final Set<String> MANAGED_ROLES = Set.of(
            "GURUKUL_ADMIN", "ADMIN", "ASSOCIATE", "TEACHER", "STUDENT", "TEMP"
    );

    private final RestClient restClient;
    private final boolean syncEnabled;
    private final String realm;
    private final String adminUsername;
    private final String adminPassword;
    private final ThreadLocal<Boolean> syncSuppressed = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Autowired
    public KeycloakProvisioningService(
            @Value("${app.keycloak.sync-enabled:false}") boolean syncEnabled,
            @Value("${app.keycloak.admin-url:http://localhost:8081}") String adminUrl,
            @Value("${app.keycloak.realm:gurukul}") String realm,
            @Value("${app.keycloak.admin-username:admin}") String adminUsername,
            @Value("${app.keycloak.admin-password:admin}") String adminPassword) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl(normalizeBaseUrl(adminUrl))
                .requestFactory(factory)
                .build();
        this.syncEnabled = syncEnabled;
        this.realm = realm;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    KeycloakProvisioningService(
            RestClient.Builder restClientBuilder,
            boolean syncEnabled,
            String adminUrl,
            String realm,
            String adminUsername,
            String adminPassword) {
        this.restClient = restClientBuilder.baseUrl(normalizeBaseUrl(adminUrl)).build();
        this.syncEnabled = syncEnabled;
        this.realm = realm;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    /**
     * Execute bootstrap operations (such as AuthDataInitializer seeding) without triggering Keycloak calls.
     */
    public void runWithoutSync(Runnable action) {
        boolean previous = Boolean.TRUE.equals(syncSuppressed.get());
        syncSuppressed.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            syncSuppressed.set(previous);
        }
    }

    public boolean isSyncActive() {
        return syncEnabled && !Boolean.TRUE.equals(syncSuppressed.get());
    }

    public void createUser(String username, String email, String rawPassword, Long companyId, Access access) {
        if (!isSyncActive()) {
            return;
        }
        String token = fetchAdminToken();
        Optional<String> existingId = findUserIdByUsername(token, username);
        String keycloakUserId;
        if (existingId.isPresent()) {
            keycloakUserId = existingId.get();
            updateUserRepresentation(token, keycloakUserId, username, email, companyId, true);
            if (StringUtils.hasText(rawPassword)) {
                resetPassword(token, keycloakUserId, rawPassword);
            }
        } else {
            Map<String, Object> body = buildUserPayload(username, email, rawPassword, companyId, true);
            ResponseEntity<Void> response = restClient.post()
                    .uri("/admin/realms/{realm}/users", realm)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            keycloakUserId = extractIdFromLocation(response.getHeaders().getLocation())
                    .or(() -> findUserIdByUsername(token, username))
                    .orElseThrow(() -> new IllegalStateException(
                            "Created Keycloak user '" + username + "' but could not resolve user ID"));
        }

        syncRealmRole(token, keycloakUserId, access);
        log.info("Synced user creation '{}' (keycloakId={}, companyId={}, role={}) to Keycloak",
                username, keycloakUserId, companyId, access);
    }

    public void updateUser(
            String previousUsername,
            String username,
            String email,
            String rawPassword,
            Long companyId,
            Access access) {
        if (!isSyncActive()) {
            return;
        }
        String token = fetchAdminToken();
        Optional<String> existingId = findUserIdByUsername(token, previousUsername);
        if (existingId.isEmpty() && !Objects.equals(previousUsername, username)) {
            existingId = findUserIdByUsername(token, username);
        }
        if (existingId.isEmpty()) {
            createUser(username, email, rawPassword, companyId, access);
            return;
        }

        String keycloakUserId = existingId.get();
        updateUserRepresentation(token, keycloakUserId, username, email, companyId, true);
        if (StringUtils.hasText(rawPassword)) {
            resetPassword(token, keycloakUserId, rawPassword);
        }
        syncRealmRole(token, keycloakUserId, access);
        log.info("Synced user update '{}' (keycloakId={}, companyId={}, role={}) to Keycloak",
                username, keycloakUserId, companyId, access);
    }

    public void deleteUser(String username) {
        if (!isSyncActive() || !StringUtils.hasText(username)) {
            return;
        }
        String token = fetchAdminToken();
        Optional<String> existingId = findUserIdByUsername(token, username);
        if (existingId.isEmpty()) {
            log.debug("Keycloak user '{}' not found during delete; skipping", username);
            return;
        }
        restClient.delete()
                .uri("/admin/realms/{realm}/users/{id}", realm, existingId.get())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity();
        log.info("Deleted user '{}' (keycloakId={}) from Keycloak", username, existingId.get());
    }

    public void deleteUserBestEffort(String username) {
        if (!isSyncActive() || !StringUtils.hasText(username)) {
            return;
        }
        try {
            deleteUser(username);
        } catch (Exception ex) {
            log.warn("Best-effort Keycloak rollback delete failed for user '{}': {}", username, ex.getMessage());
        }
    }

    public void updateUserBestEffort(
            String previousUsername,
            String username,
            String email,
            String rawPassword,
            Long companyId,
            Access access) {
        if (!isSyncActive()) {
            return;
        }
        try {
            updateUser(previousUsername, username, email, rawPassword, companyId, access);
        } catch (Exception ex) {
            log.warn("Best-effort Keycloak rollback update failed for user '{}': {}", username, ex.getMessage());
        }
    }

    private String fetchAdminToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", adminUsername);
        form.add("password", adminPassword);

        TokenResponse tokenResponse = restClient.post()
                .uri("/realms/master/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);

        if (tokenResponse == null || !StringUtils.hasText(tokenResponse.access_token())) {
            throw new IllegalStateException("Failed to obtain Keycloak admin access token");
        }
        return tokenResponse.access_token();
    }

    private Optional<String> findUserIdByUsername(String token, String username) {
        if (!StringUtils.hasText(username)) {
            return Optional.empty();
        }
        List<KeycloakUserRep> users = restClient.get()
                .uri("/admin/realms/{realm}/users?username={username}&exact=true", realm, username)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        if (users == null || users.isEmpty()) {
            return Optional.empty();
        }
        return users.stream()
                .filter(u -> u.username() != null && u.username().equalsIgnoreCase(username))
                .map(KeycloakUserRep::id)
                .filter(StringUtils::hasText)
                .findFirst();
    }

    private void updateUserRepresentation(
            String token,
            String keycloakUserId,
            String username,
            String email,
            Long companyId,
            boolean enabled) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("email", email);
        body.put("enabled", enabled);
        body.put("emailVerified", true);
        if (companyId != null) {
            body.put("attributes", Map.of("company_id", List.of(String.valueOf(companyId))));
        }
        restClient.put()
                .uri("/admin/realms/{realm}/users/{id}", realm, keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private void resetPassword(String token, String keycloakUserId, String rawPassword) {
        Map<String, Object> cred = Map.of(
                "type", "password",
                "value", rawPassword,
                "temporary", false
        );
        restClient.put()
                .uri("/admin/realms/{realm}/users/{id}/reset-password", realm, keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(cred)
                .retrieve()
                .toBodilessEntity();
    }

    private void syncRealmRole(String token, String keycloakUserId, Access access) {
        if (access == null) {
            return;
        }
        String targetRoleName = access.name();
        List<RoleRep> currentRoles = restClient.get()
                .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        boolean alreadyAssigned = false;
        List<RoleRep> rolesToRemove = new ArrayList<>();
        if (currentRoles != null) {
            for (RoleRep role : currentRoles) {
                if (targetRoleName.equalsIgnoreCase(role.name())) {
                    alreadyAssigned = true;
                } else if (role.name() != null && MANAGED_ROLES.contains(role.name().toUpperCase())) {
                    rolesToRemove.add(role);
                }
            }
        }

        if (!rolesToRemove.isEmpty()) {
            restClient.method(HttpMethod.DELETE)
                    .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, keycloakUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(rolesToRemove)
                    .retrieve()
                    .toBodilessEntity();
        }

        if (!alreadyAssigned) {
            RoleRep targetRole = restClient.get()
                    .uri("/admin/realms/{realm}/roles/{roleName}", realm, targetRoleName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(RoleRep.class);
            if (targetRole == null || !StringUtils.hasText(targetRole.id())) {
                throw new IllegalStateException("Keycloak realm role not found: " + targetRoleName);
            }
            restClient.post()
                    .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, keycloakUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(targetRole))
                    .retrieve()
                    .toBodilessEntity();
        }
    }

    private Map<String, Object> buildUserPayload(
            String username,
            String email,
            String rawPassword,
            Long companyId,
            boolean enabled) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("email", email);
        body.put("enabled", enabled);
        body.put("emailVerified", true);
        if (companyId != null) {
            body.put("attributes", Map.of("company_id", List.of(String.valueOf(companyId))));
        }
        if (StringUtils.hasText(rawPassword)) {
            body.put("credentials", List.of(Map.of(
                    "type", "password",
                    "value", rawPassword,
                    "temporary", false
            )));
        }
        return body;
    }

    private Optional<String> extractIdFromLocation(URI location) {
        if (location == null || !StringUtils.hasText(location.getPath())) {
            return Optional.empty();
        }
        String path = location.getPath();
        int idx = path.lastIndexOf('/');
        if (idx >= 0 && idx < path.length() - 1) {
            return Optional.of(path.substring(idx + 1));
        }
        return Optional.empty();
    }

    private static String normalizeBaseUrl(String adminUrl) {
        if (!StringUtils.hasText(adminUrl)) {
            return "http://localhost:8081";
        }
        return adminUrl.endsWith("/") ? adminUrl.substring(0, adminUrl.length() - 1) : adminUrl;
    }

    record TokenResponse(String access_token) {
    }

    record KeycloakUserRep(String id, String username, String email) {
    }

    record RoleRep(String id, String name) {
    }
}
