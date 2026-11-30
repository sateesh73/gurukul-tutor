package com.gurukul.authservice.web;

import com.gurukul.authservice.BaseIntegrationTest;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import com.gurukul.authservice.dto.CreateUserRequest;
import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.user.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
@DisplayName("User Controller Tests with Testcontainers")
class UserControllerTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CompanyService companyService;

    @Autowired
    private UserService userService;

    private static JwtRequestPostProcessor gurukulAdminJwt() {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"), new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.claim("preferred_username", "sateesh").claim("company_id", 1L));
    }

    @Test
    @DisplayName("GET /api/v1/users - Should reject unauthenticated requests with 401 Unauthorized")
    void shouldReturnUnauthorizedWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required. Please provide a valid JWT token."));
    }

    @Test
    @DisplayName("POST /api/v1/users - Should register new academic faculty via REST API with GURUKUL_ADMIN JWT")
    void shouldCreateUser() throws Exception {
        String requestBody = """
                {
                    "username": "dr.vikas.swarup",
                    "email": "vikas.swarup@gurukul.com",
                    "password": "FacultySecure@2026",
                    "companyId": 1,
                    "role": "TEACHER"
                }
                """;

        mockMvc.perform(post("/api/v1/users")
                        .with(gurukulAdminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/users/")))
                .andExpect(jsonPath("$.username").value("dr.vikas.swarup"))
                .andExpect(jsonPath("$.email").value("vikas.swarup@gurukul.com"))
                .andExpect(jsonPath("$.access").value("TEACHER"));
    }

    @Test
    @DisplayName("GET /api/v1/users - Should retrieve all registered members via REST API with GURUKUL_ADMIN JWT")
    void shouldGetAllUsers() throws Exception {
        mockMvc.perform(get("/api/v1/users")
                        .with(gurukulAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("GET /api/v1/users/{id} - Should fetch user profile by ID with JWT")
    void shouldGetUserById() throws Exception {
        String createBody = """
                {
                    "username": "kavita.krishnan",
                    "email": "kavita.krishnan@tcs.com",
                    "password": "TcsPassword#2026",
                    "companyId": 1,
                    "role": "ASSOCIATE"
                }
                """;

        String responseBody = mockMvc.perform(post("/api/v1/users")
                                .with(gurukulAdminJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/users/")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        long userId = extractUserId(responseBody);

        mockMvc.perform(get("/api/v1/users/" + userId)
                        .with(gurukulAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("kavita.krishnan"))
                .andExpect(jsonPath("$.email").value("kavita.krishnan@tcs.com"))
                .andExpect(jsonPath("$.access").value("ASSOCIATE"));
    }

    @Test
    @DisplayName("PUT /api/v1/users/{id} - Should support UpdateUserRequest with optional password and reject short password with 400")
    void shouldUpdateUserAndValidateOptionalPassword() throws Exception {
        UserDto created = userService.create(new CreateUserRequest(
                "alok.nath", "alok.nath@gurukul.com", "InitialPassword@2026", 1L, "STUDENT"
        ));

        // Update without password (blank string) -> succeeds
        String updateWithoutPassword = """
                {
                    "username": "prof.alok.nath",
                    "email": "prof.alok.nath@gurukul.com",
                    "password": "",
                    "companyId": 1,
                    "role": "TEACHER"
                }
                """;

        mockMvc.perform(put("/api/v1/users/" + created.userId())
                        .with(gurukulAdminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateWithoutPassword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("prof.alok.nath"))
                .andExpect(jsonPath("$.email").value("prof.alok.nath@gurukul.com"))
                .andExpect(jsonPath("$.access").value("TEACHER"));

        // Non-blank password < 6 chars -> 400 BAD_REQUEST
        String shortPasswordBody = """
                {
                    "username": "prof.alok.nath",
                    "email": "prof.alok.nath@gurukul.com",
                    "password": "123",
                    "companyId": 1,
                    "role": "TEACHER"
                }
                """;

        mockMvc.perform(put("/api/v1/users/" + created.userId())
                        .with(gurukulAdminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shortPasswordBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("DELETE /api/v1/users/{id} - Should delete member account via REST API with GURUKUL_ADMIN JWT")
    void shouldDeleteUser() throws Exception {
        UserDto created = userService.create(new CreateUserRequest(
                "sunita.williams", "sunita.williams@nasa.gov", "NasaPassword!2026", 1L, "STUDENT"
        ));

        mockMvc.perform(delete("/api/v1/users/" + created.userId())
                        .with(gurukulAdminJwt()))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("RBAC negative tests - TEACHER/STUDENT/TEMP cannot list company users or read other profiles, ASSOCIATE cannot create/manage ADMIN")
    void shouldEnforceRbacAcrossRoles() throws Exception {
        CompanyDto company = companyService.create(new CreateCompanyRequest("RBAC Academy", "RBAC_ACAD"));
        UserDto companyAdmin = userService.create(new CreateUserRequest(
                "rbac.admin", "rbac.admin@rbac.edu", "AdminPass@123", company.companyId(), "ADMIN"
        ));
        UserDto student1 = userService.create(new CreateUserRequest(
                "rbac.student1", "student1@rbac.edu", "StudPass@123", company.companyId(), "STUDENT"
        ));
        UserDto student2 = userService.create(new CreateUserRequest(
                "rbac.student2", "student2@rbac.edu", "StudPass@123", company.companyId(), "STUDENT"
        ));

        for (String role : new String[]{"ROLE_TEACHER", "ROLE_STUDENT", "ROLE_TEMP"}) {
            JwtRequestPostProcessor caller = jwt()
                    .authorities(new SimpleGrantedAuthority(role))
                    .jwt(j -> j.claim("preferred_username", "rbac.student1").claim("company_id", company.companyId()));

            mockMvc.perform(get("/api/v1/users").with(caller)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/users/page").with(caller)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/users/company/" + company.companyId()).with(caller)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/users/company/" + company.companyId() + "/page").with(caller)).andExpect(status().isForbidden());
        }

        // Student can access self by ID and username, but not another user
        JwtRequestPostProcessor studentCaller = jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))
                .jwt(j -> j.claim("preferred_username", "rbac.student1").claim("company_id", company.companyId()));

        mockMvc.perform(get("/api/v1/users/" + student1.userId()).with(studentCaller)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users/username/rbac.student1").with(studentCaller)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users/" + student2.userId()).with(studentCaller)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/users/username/rbac.student2").with(studentCaller)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/users/" + student2.userId()).with(studentCaller)).andExpect(status().isForbidden());

        // ASSOCIATE restrictions
        JwtRequestPostProcessor associateCaller = jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_ASSOCIATE"))
                .jwt(j -> j.claim("preferred_username", "rbac.assoc").claim("company_id", company.companyId()));

        // ASSOCIATE can list company users and create TEACHER
        mockMvc.perform(get("/api/v1/users/company/" + company.companyId()).with(associateCaller))
                .andExpect(status().isOk());

        String createAdminPayload = String.format("""
                {
                    "username": "rogue.admin",
                    "email": "rogue.admin@rbac.edu",
                    "password": "Password@123",
                    "companyId": %d,
                    "role": "ADMIN"
                }
                """, company.companyId());
        mockMvc.perform(post("/api/v1/users")
                        .with(associateCaller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAdminPayload))
                .andExpect(status().isForbidden());

        // ASSOCIATE cannot update or delete an ADMIN
        mockMvc.perform(put("/api/v1/users/" + companyAdmin.userId())
                        .with(associateCaller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"rbac.admin\",\"email\":\"rbac.admin@rbac.edu\",\"role\":\"TEACHER\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/users/" + companyAdmin.userId())
                        .with(associateCaller))
                .andExpect(status().isForbidden());

        // ASSOCIATE cannot promote a STUDENT to ADMIN
        mockMvc.perform(put("/api/v1/users/" + student1.userId())
                        .with(associateCaller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"rbac.student1\",\"email\":\"student1@rbac.edu\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    private long extractUserId(String json) {
        String userIdStr = json.replaceAll(".*\"userId\":(\\d+).*", "$1");
        return Long.parseLong(userIdStr);
    }
}
