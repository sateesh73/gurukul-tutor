package com.gurukul.authservice.web;

import com.gurukul.authservice.BaseIntegrationTest;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import com.gurukul.authservice.security.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class AuditLogIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CompanyService companyService;

    @Test
    void recordsAuditEventsWithCorrelationIdAndEnforcesTenantAccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        CompanyDto company = companyService.create(new CreateCompanyRequest("Audit Academy " + suffix, "AUD" + suffix));

        var gurukulAdminJwt = jwt()
                .jwt(j -> j.subject("g-admin").claim("preferred_username", "sateesh").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"), new SimpleGrantedAuthority("ROLE_ADMIN"));

        // Perform context switch with explicit X-Correlation-Id
        mockMvc.perform(post("/api/v1/auth/context-switch")
                        .with(gurukulAdminJwt)
                        .header(CorrelationIdFilter.CORRELATION_HEADER, "corr-audit-99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":" + company.companyId() + ",\"targetAccess\":\"TEACHER\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.CORRELATION_HEADER, "corr-audit-99"));

        // Gurukul Admin can query audit logs and see CONTEXT_SWITCH with correlationId
        mockMvc.perform(get("/api/v1/audit-logs")
                        .with(gurukulAdminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].action", hasItem("CONTEXT_SWITCH")))
                .andExpect(jsonPath("$[*].correlationId", hasItem("corr-audit-99")));

        // Teacher cannot read audit logs (403)
        var teacherJwt = jwt()
                .jwt(j -> j.subject("tch").claim("preferred_username", "tch1").claim("company_id", company.companyId()))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        mockMvc.perform(get("/api/v1/audit-logs")
                        .with(teacherJwt))
                .andExpect(status().isForbidden());
    }
}
