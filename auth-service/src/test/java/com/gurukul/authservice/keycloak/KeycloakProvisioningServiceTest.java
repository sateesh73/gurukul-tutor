package com.gurukul.authservice.keycloak;

import com.gurukul.authservice.user.Access;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class KeycloakProvisioningServiceTest {

    private static final String ADMIN_URL = "http://keycloak:8080";
    private static final String REALM = "gurukul";

    @Test
    void createUserShouldSyncUserAttributesAndRealmRole() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakProvisioningService service = new KeycloakProvisioningService(
                builder, true, ADMIN_URL, REALM, "admin", "admin"
        );

        server.expect(requestTo(ADMIN_URL + "/realms/master/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"kc-admin-jwt\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users?username=alice.prof&exact=true"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer kc-admin-jwt"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer kc-admin-jwt"))
                .andExpect(content().string(containsString("\"company_id\":[\"42\"]")))
                .andExpect(content().string(containsString("\"alice.prof\"")))
                .andRespond(withCreatedEntity(URI.create(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1")));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/roles/TEACHER"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"role-teacher-id\",\"name\":\"TEACHER\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"name\":\"TEACHER\"")))
                .andRespond(withNoContent());

        assertThatCode(() -> service.createUser("alice.prof", "alice@school.edu", "Secret@123", 42L, Access.TEACHER))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void updateUserShouldUpdateDetailsPasswordAndSwapRoles() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakProvisioningService service = new KeycloakProvisioningService(
                builder, true, ADMIN_URL, REALM, "admin", "admin"
        );

        server.expect(requestTo(ADMIN_URL + "/realms/master/protocol/openid-connect/token"))
                .andRespond(withSuccess("{\"access_token\":\"kc-admin-jwt\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users?username=alice.old&exact=true"))
                .andRespond(withSuccess("[{\"id\":\"kc-uid-1\",\"username\":\"alice.old\",\"email\":\"old@school.edu\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("\"alice.new\"")))
                .andExpect(content().string(containsString("\"company_id\":[\"42\"]")))
                .andRespond(withNoContent());

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/reset-password"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("\"NewSecret@123\"")))
                .andRespond(withNoContent());

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"role-student-id\",\"name\":\"STUDENT\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(content().string(containsString("\"STUDENT\"")))
                .andRespond(withNoContent());

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/roles/ASSOCIATE"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"role-assoc-id\",\"name\":\"ASSOCIATE\"}", MediaType.APPLICATION_JSON));

        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-1/role-mappings/realm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("\"ASSOCIATE\"")))
                .andRespond(withNoContent());

        assertThatCode(() -> service.updateUser("alice.old", "alice.new", "new@school.edu", "NewSecret@123", 42L, Access.ASSOCIATE))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    void deleteUserShouldDeleteWhenFoundAndNoOpWhenDisabled() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        KeycloakProvisioningService disabled = new KeycloakProvisioningService(
                builder, false, ADMIN_URL, REALM, "admin", "admin"
        );
        disabled.createUser("nobody", "n@x.com", "pw", 1L, Access.STUDENT);
        disabled.deleteUser("nobody");
        server.verify();

        KeycloakProvisioningService enabled = new KeycloakProvisioningService(
                builder, true, ADMIN_URL, REALM, "admin", "admin"
        );
        server.expect(requestTo(ADMIN_URL + "/realms/master/protocol/openid-connect/token"))
                .andRespond(withSuccess("{\"access_token\":\"kc-admin-jwt\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users?username=alice.del&exact=true"))
                .andRespond(withSuccess("[{\"id\":\"kc-uid-9\",\"username\":\"alice.del\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ADMIN_URL + "/admin/realms/gurukul/users/kc-uid-9"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withNoContent());

        enabled.deleteUser("alice.del");
        server.verify();
    }

    @Test
    void deleteUserBestEffortShouldSwallowKeycloakErrors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakProvisioningService service = new KeycloakProvisioningService(
                builder, true, ADMIN_URL, REALM, "admin", "admin"
        );

        server.expect(requestTo(ADMIN_URL + "/realms/master/protocol/openid-connect/token"))
                .andRespond(withServerError());

        assertThatCode(() -> service.deleteUserBestEffort("alice.err"))
                .doesNotThrowAnyException();
        server.verify();
    }
}
