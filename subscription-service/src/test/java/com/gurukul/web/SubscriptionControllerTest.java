package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CreateProductRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Subscription & Product Controller Authorization Tests")
class SubscriptionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void cleanUp() {
        mongoTemplate.dropCollection("products");
        mongoTemplate.dropCollection("company_subscriptions");
        mongoTemplate.dropCollection("student_subscriptions");
        mongoTemplate.dropCollection("purchase_orders");
    }

    @Test
    @DisplayName("Full controller coverage: Gurukul Admin, Company Admin, Student, validation, conflicts, and 404/403")
    void shouldCoverAllControllerEndpointsAndErrors() throws Exception {
        var gurukulAdmin = jwt().jwt(j -> j.subject("gurukul-admin").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_GURUKUL_ADMIN"));
        var company2Admin = jwt().jwt(j -> j.subject("comp2-admin").claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        var company2Student = jwt().jwt(j -> j.subject("comp2-student").claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        CreateProductRequest courseProduct = new CreateProductRequest(
                "COURSE", "Course Product", "LMS Course Catalog", new BigDecimal("199.00"), true);

        // Validation error (400)
        mockMvc.perform(post("/api/v1/products")
                        .with(gurukulAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProductRequest("", "", "", new BigDecimal("-1"), true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // Company 2 Admin CANNOT create platform product -> 403
        mockMvc.perform(post("/api/v1/products")
                        .with(company2Admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseProduct)))
                .andExpect(status().isForbidden());

        // Gurukul Admin creates & updates COURSE product -> 201 / 200, duplicate -> 409
        mockMvc.perform(post("/api/v1/products")
                        .with(gurukulAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseProduct)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productCode").value("COURSE"));

        mockMvc.perform(post("/api/v1/products")
                        .with(gurukulAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(courseProduct)))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/products/COURSE")
                        .with(gurukulAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProductRequest("COURSE", "Course Pro", "Updated", new BigDecimal("249.00"), true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Course Pro"));

        // List products as Gurukul Admin vs Student
        mockMvc.perform(get("/api/v1/products").with(gurukulAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/v1/products").with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Student CANNOT subscribe before Company 2 enrolls -> 403
        mockMvc.perform(post("/api/v1/subscriptions/students/packages")
                        .with(company2Student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30))))
                .andExpect(status().isForbidden());

        // Company 2 Admin enrolls Company 2 in COURSE product -> 201
        mockMvc.perform(post("/api/v1/subscriptions/companies/enroll")
                        .with(company2Admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EnrollCompanyProductRequest("COURSE", 30))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.companyId").value(2));

        mockMvc.perform(get("/api/v1/subscriptions/companies/me").with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/v1/subscriptions/companies/me/products/COURSE/active").with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // Student subscribes, purchases item, checks access, lists subscriptions & orders, cancels package
        mockMvc.perform(post("/api/v1/subscriptions/students/packages")
                        .with(company2Student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new StudentSubscribePackageRequest("COURSE", SubscriptionPackage.GOLD, 30))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/subscriptions/students/items")
                        .with(company2Student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new StudentPurchaseItemRequest("COURSE", "standalone-1", new BigDecimal("29.00")))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/subscriptions/students/me").with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/v1/subscriptions/students/me/products/COURSE/items/standalone-1/access")
                        .param("itemPackage", "NONE")
                        .with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAccess").value(true));

        mockMvc.perform(get("/api/v1/subscriptions/me/orders").with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(delete("/api/v1/subscriptions/students/products/COURSE/package")
                        .with(company2Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Cancel missing product -> 404
        mockMvc.perform(delete("/api/v1/subscriptions/students/products/UNKNOWN/package")
                        .with(company2Student))
                .andExpect(status().isNotFound());

        // Gurukul Admin inspects & cancels Company 2's subscription
        mockMvc.perform(get("/api/v1/subscriptions/admin/companies/2").with(gurukulAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(delete("/api/v1/subscriptions/admin/companies/2/products/COURSE").with(gurukulAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Gurukul Admin can also cancel own company product via /companies/products/{code}
        mockMvc.perform(post("/api/v1/subscriptions/companies/enroll")
                        .with(gurukulAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EnrollCompanyProductRequest("COURSE", 30))))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/subscriptions/companies/products/COURSE").with(gurukulAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }
}
