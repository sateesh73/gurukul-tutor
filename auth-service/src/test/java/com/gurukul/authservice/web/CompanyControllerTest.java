package com.gurukul.authservice.web;

import com.gurukul.authservice.BaseIntegrationTest;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
@DisplayName("Company Controller Tests with Testcontainers")
class CompanyControllerTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CompanyService companyService;

    private static JwtRequestPostProcessor gurukulAdminJwt() {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"), new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.claim("preferred_username", "sateesh").claim("company_id", 1L));
    }

    @Test
    @DisplayName("GET /api/v1/companies - Should reject unauthenticated requests with 401 Unauthorized")
    void shouldReturnUnauthorizedWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/companies"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required. Please provide a valid JWT token."));
    }

    @Test
    @DisplayName("POST /api/v1/companies - Should register educational partner via REST API with GURUKUL_ADMIN JWT")
    void shouldCreateCompany() throws Exception {
        String requestBody = """
                {
                    "name": "Tata Institute of Fundamental Research",
                    "code": "TIFR_MUMBAI"
                }
                """;

        mockMvc.perform(post("/api/v1/companies")
                        .with(gurukulAdminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/companies/")))
                .andExpect(jsonPath("$.name").value("Tata Institute of Fundamental Research"))
                .andExpect(jsonPath("$.code").value("TIFR_MUMBAI"));
    }

    @Test
    @DisplayName("POST /api/v1/companies - Should reject hardcoded username 'sateesh.kumar' without admin role")
    void shouldRejectHardcodedUsernameBypass() throws Exception {
        String requestBody = """
                {
                    "name": "Spoofed University",
                    "code": "SPOOF_UNIV"
                }
                """;

        mockMvc.perform(post("/api/v1/companies")
                        .with(jwt().jwt(j -> j.claim("preferred_username", "sateesh.kumar")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/v1/companies - Should retrieve all registered partner organizations with GURUKUL_ADMIN JWT")
    void shouldGetAllCompanies() throws Exception {
        mockMvc.perform(get("/api/v1/companies")
                        .with(gurukulAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("GET /api/v1/companies/page - Non-Gurukul user receives only own company on page 0 and empty on page 1")
    void shouldReturnOnlyOwnCompanyInPagedEndpointForNonGurukulAdmin() throws Exception {
        CompanyDto companyA = companyService.create(new CreateCompanyRequest("Paged Alpha", "PAGED_A"));
        companyService.create(new CreateCompanyRequest("Paged Beta", "PAGED_B"));

        JwtRequestPostProcessor tenantAdmin = jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(j -> j.claim("preferred_username", "paged_a_admin")
                        .claim("company_id", companyA.companyId()));

        mockMvc.perform(get("/api/v1/companies/page?page=0&size=20")
                        .with(tenantAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].companyId").value(companyA.companyId()))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/companies/page?page=1&size=20")
                        .with(tenantAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/companies/{id} - Should fetch company profile by ID with JWT")
    void shouldGetCompanyById() throws Exception {
        String createBody = """
                {
                    "name": "Indian Institute of Science",
                    "code": "IISC_BLR"
                }
                """;

        String responseBody = mockMvc.perform(post("/api/v1/companies")
                                .with(gurukulAdminJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/companies/")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        long companyId = extractCompanyId(responseBody);

        mockMvc.perform(get("/api/v1/companies/" + companyId)
                        .with(gurukulAdminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Indian Institute of Science"))
                .andExpect(jsonPath("$.code").value("IISC_BLR"));
    }

    @Test
    @DisplayName("PUT /api/v1/companies/{id} - Should enforce isCompanyAdmin and forbid non-admin company members")
    void shouldUpdateCompanyWithProperRbac() throws Exception {
        CompanyDto tenant = companyService.create(new CreateCompanyRequest("National University of Singapore", "NUS_INIT"));

        String updateNameOnly = """
                {
                    "name": "National University of Singapore - Updated",
                    "code": "NUS_INIT"
                }
                """;

        // Student/Associate in same company cannot update company
        mockMvc.perform(put("/api/v1/companies/" + tenant.companyId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ASSOCIATE"))
                                .jwt(j -> j.claim("preferred_username", "nus_assoc").claim("company_id", tenant.companyId())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateNameOnly))
                .andExpect(status().isForbidden());

        // Own company ADMIN can update name (keeping code)
        mockMvc.perform(put("/api/v1/companies/" + tenant.companyId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                                .jwt(j -> j.claim("preferred_username", "nus_admin").claim("company_id", tenant.companyId())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateNameOnly))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("National University of Singapore - Updated"));

        // Gurukul admin can update code as well
        String updateWithCode = """
                {
                    "name": "National University of Singapore - Global Campus",
                    "code": "NUS_GLOBAL"
                }
                """;

        mockMvc.perform(put("/api/v1/companies/" + tenant.companyId())
                        .with(gurukulAdminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateWithCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("National University of Singapore - Global Campus"))
                .andExpect(jsonPath("$.code").value("NUS_GLOBAL"));
    }

    @Test
    @DisplayName("DELETE /api/v1/companies/{id} - Should delete partner institution with GURUKUL_ADMIN JWT")
    void shouldDeleteCompany() throws Exception {
        String createBody = """
                {
                    "name": "Decommissioned Testing Center",
                    "code": "DECOM_TEST_CTR"
                }
                """;

        String responseBody = mockMvc.perform(post("/api/v1/companies")
                                .with(gurukulAdminJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createBody))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        long companyId = extractCompanyId(responseBody);

        // Non-Gurukul admin cannot delete
        mockMvc.perform(delete("/api/v1/companies/" + companyId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                                .jwt(j -> j.claim("preferred_username", "decom_admin").claim("company_id", companyId))))
                .andExpect(status().isForbidden());

        // Gurukul admin can delete
        mockMvc.perform(delete("/api/v1/companies/" + companyId)
                        .with(gurukulAdminJwt()))
                .andExpect(status().isNoContent());
    }

    private long extractCompanyId(String json) {
        String companyIdStr = json.replaceAll(".*\"companyId\":(\\d+).*", "$1");
        return Long.parseLong(companyIdStr);
    }
}
