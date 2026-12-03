package com.gurukul.authservice.web;

import com.gurukul.authservice.BaseIntegrationTest;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import com.gurukul.authservice.dto.CreateUserRequest;
import com.gurukul.authservice.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class ContextSwitchIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CompanyService companyService;

    @Autowired
    private UserService userService;

    private Long nalandaId;
    private Long vikramId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        CompanyDto nalanda = companyService.create(new CreateCompanyRequest("Nalanda " + suffix, "NAL" + suffix));
        CompanyDto vikram = companyService.create(new CreateCompanyRequest("Vikram " + suffix, "VIK" + suffix));
        nalandaId = nalanda.companyId();
        vikramId = vikram.companyId();

        userService.create(new CreateUserRequest("nal_adm_" + suffix, "adm_" + suffix + "@nal.edu", "pass1234", nalandaId, "ADMIN"));
        userService.create(new CreateUserRequest("nal_tch_" + suffix, "tch_" + suffix + "@nal.edu", "pass1234", nalandaId, "TEACHER"));
        userService.create(new CreateUserRequest("nal_stu_" + suffix, "stu_" + suffix + "@nal.edu", "pass1234", nalandaId, "STUDENT"));
        userService.create(new CreateUserRequest("vik_stu_" + suffix, "stu_" + suffix + "@vik.edu", "pass1234", vikramId, "STUDENT"));
    }

    @Test
    void gurukulAdminCanContextSwitchAndEditTargetCompanyAsAdmin() throws Exception {
        var gurukulAdminJwt = jwt()
                .jwt(j -> j.subject("g-admin").claim("preferred_username", "sateesh").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"), new SimpleGrantedAuthority("ROLE_ADMIN"));

        // 1. Switch context endpoint returns ADMIN effectiveAccess
        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(gurukulAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + nalandaId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCompanyId").value(nalandaId))
                .andExpect(jsonPath("$.effectiveAccess").value("ADMIN"))
                .andExpect(jsonPath("$.switched").value(true));

        // 2. With X-Company-Context header, /companies and /users are scoped to Nalanda
        mockMvc.perform(get("/api/v1/companies")
                        .with(gurukulAdminJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].companyId").value(nalandaId));

        mockMvc.perform(get("/api/v1/users")
                        .with(gurukulAdminJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyId").value(nalandaId));

        // 3. Gurukul Admin can edit Nalanda while context-switched
        mockMvc.perform(put("/api/v1/companies/" + nalandaId)
                        .with(gurukulAdminJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCompanyRequest("Nalanda Updated", "NALUPD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Nalanda Updated"));
    }

    @Test
    void gurukulAssociateCanContextSwitchWithAssociateAccessOnly() throws Exception {
        var gurukulAssociateJwt = jwt()
                .jwt(j -> j.subject("g-assoc").claim("preferred_username", "g.assoc").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ASSOCIATE"));

        // 1. Switch context succeeds with ASSOCIATE effectiveAccess
        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(gurukulAssociateJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + nalandaId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCompanyId").value(nalandaId))
                .andExpect(jsonPath("$.effectiveAccess").value("ASSOCIATE"))
                .andExpect(jsonPath("$.switched").value(true));

        // 2. Can read Nalanda users & create TEACHER in Nalanda
        mockMvc.perform(get("/api/v1/users")
                        .with(gurukulAssociateJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId)))
                .andExpect(status().isOk());

        String uniq = UUID.randomUUID().toString().substring(0, 5);
        mockMvc.perform(post("/api/v1/users")
                        .with(gurukulAssociateJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUserRequest("assoc_tch_" + uniq, "at_" + uniq + "@nal.edu", "pass1234", nalandaId, "TEACHER"))))
                .andExpect(status().isCreated());

        // 3. Cannot create ADMIN or edit company metadata as ASSOCIATE
        mockMvc.perform(post("/api/v1/users")
                        .with(gurukulAssociateJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateUserRequest("assoc_adm_" + uniq, "aa_" + uniq + "@nal.edu", "pass1234", nalandaId, "ADMIN"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/companies/" + nalandaId)
                        .with(gurukulAssociateJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCompanyRequest("Blocked", "BLK"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonGurukulAdminCannotSwitchContextToAnotherCompany() throws Exception {
        var nalandaAdminJwt = jwt()
                .jwt(j -> j.subject("n-admin").claim("preferred_username", "nal.admin").claim("company_id", nalandaId))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(nalandaAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + vikramId + "}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users")
                        .with(nalandaAdminJwt)
                        .header("X-Company-Context", String.valueOf(vikramId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void gurukulAdminCanDowngradeTargetAccessTopToBottomAndAssociateCannotEscalate() throws Exception {
        var gurukulAdminJwt = jwt()
                .jwt(j -> j.subject("g-admin").claim("preferred_username", "sateesh").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"), new SimpleGrantedAuthority("ROLE_ADMIN"));

        // 1. Gurukul Admin can switch to Nalanda as TEACHER
        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(gurukulAdminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + nalandaId + ",\"targetAccess\":\"TEACHER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCompanyId").value(nalandaId))
                .andExpect(jsonPath("$.effectiveAccess").value("TEACHER"))
                .andExpect(jsonPath("$.switched").value(true));

        // 2. When downgraded to TEACHER via X-Access-Context, cannot list company users
        mockMvc.perform(get("/api/v1/users")
                        .with(gurukulAdminJwt)
                        .header("X-Company-Context", String.valueOf(nalandaId))
                        .header("X-Access-Context", "TEACHER"))
                .andExpect(status().isForbidden());

        // 3. Gurukul Associate cannot escalate to ADMIN
        var gurukulAssociateJwt = jwt()
                .jwt(j -> j.subject("g-assoc").claim("preferred_username", "g.assoc").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ASSOCIATE"));

        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(gurukulAssociateJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + nalandaId + ",\"targetAccess\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }
}
