package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.security.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ResourceControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createsUpdatesListsAndDeletesPackagedResourceTools() throws Exception {
        var teacherJwt = jwt()
                .jwt(j -> j
                        .subject("t1")
                        .claim("preferred_username", "ananya_teacher")
                        .claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        // 1. Create packaged NOTES resource
        String createResp = mockMvc.perform(post("/api/v1/resources")
                        .with(teacherJwt)
                        .header(CorrelationIdFilter.CORRELATION_HEADER, "res-corr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Physics Formula Sheet",
                                  "description": "Sellable revision notes for Grade 12",
                                  "toolType": "NOTES",
                                  "productCode": "NOTES",
                                  "subscriptionPackage": "GOLD",
                                  "targetAudience": "STUDENT",
                                  "price": 9.99,
                                  "sellable": true,
                                  "payload": { "pages": 14, "format": "PDF" }
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(CorrelationIdFilter.CORRELATION_HEADER, "res-corr-1"))
                .andExpect(jsonPath("$.toolType").value("NOTES"))
                .andExpect(jsonPath("$.productCode").value("NOTES"))
                .andExpect(jsonPath("$.subscriptionPackage").value("GOLD"))
                .andExpect(jsonPath("$.companyId").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String resourceId = com.jayway.jsonpath.JsonPath.read(createResp, "$.resourceId");

        // 2. Update resource (package -> PLATINUM, price -> 14.99)
        mockMvc.perform(put("/api/v1/resources/" + resourceId)
                        .with(teacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Physics Formula Sheet Pro",
                                  "description": "Updated with solved examples",
                                  "toolType": "NOTES",
                                  "productCode": "NOTES",
                                  "subscriptionPackage": "PLATINUM",
                                  "targetAudience": "STUDENT",
                                  "price": 14.99,
                                  "sellable": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Physics Formula Sheet Pro"))
                .andExpect(jsonPath("$.subscriptionPackage").value("PLATINUM"))
                .andExpect(jsonPath("$.price").value(14.99));

        // 3. List by subscriptionPackage
        mockMvc.perform(get("/api/v1/resources")
                        .param("subscriptionPackage", "PLATINUM")
                        .with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].resourceId").value(resourceId));

        // 4. Delete
        mockMvc.perform(delete("/api/v1/resources/" + resourceId)
                        .with(teacherJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/resources/" + resourceId)
                        .with(teacherJwt))
                .andExpect(status().isNotFound());
    }
}
