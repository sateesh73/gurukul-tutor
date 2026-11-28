package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Course Controller Authorization & CRUD Tests")
class CourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseService courseService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("Access levels 1 (ADMIN), 2 (ASSOCIATE), 3 (TEACHER) can create, update, and delete courses")
    void privilegedUsersCanMutateCourses() throws Exception {
        for (String role : new String[]{"ROLE_ADMIN", "ROLE_ASSOCIATE", "ROLE_TEACHER"}) {
            CreateCourseRequest createReq = new CreateCourseRequest(
                    "Course-" + role + "-" + System.nanoTime(),
                    "Description",
                    new BigDecimal("45.00"),
                    SubscriptionPackage.GOLD
            );

            String responseJson = mockMvc.perform(post("/api/v1/courses")
                            .with(jwt().authorities(new SimpleGrantedAuthority(role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(createReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value(createReq.name()))
                    .andExpect(jsonPath("$.subscriptionPackage").value("GOLD"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            CourseDto created = objectMapper.readValue(responseJson, CourseDto.class);

            CreateCourseRequest updateReq = new CreateCourseRequest(
                    createReq.name() + "-Updated",
                    "Updated",
                    new BigDecimal("55.00"),
                    SubscriptionPackage.PLATINUM
            );

            mockMvc.perform(put("/api/v1/courses/" + created.courseId())
                            .with(jwt().authorities(new SimpleGrantedAuthority(role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.subscriptionPackage").value("PLATINUM"));

            mockMvc.perform(delete("/api/v1/courses/" + created.courseId())
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    @DisplayName("Access levels 4 (STUDENT) and 5 (TEMP) cannot create, update, or delete courses")
    void lowPrivilegeUsersCannotMutateCourses() throws Exception {
        CourseDto existing = courseService.create(new CreateCourseRequest(
                "Protected-Course-" + System.nanoTime(),
                "Desc",
                new BigDecimal("25.00"),
                SubscriptionPackage.SILVER
        ));

        CreateCourseRequest req = new CreateCourseRequest(
                "Attempt-" + System.nanoTime(),
                "Desc",
                new BigDecimal("10.00"),
                SubscriptionPackage.NONE
        );

        for (String role : new String[]{"ROLE_STUDENT", "ROLE_TEMP"}) {
            mockMvc.perform(post("/api/v1/courses")
                            .with(jwt().authorities(new SimpleGrantedAuthority(role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/v1/courses/" + existing.courseId())
                            .with(jwt().authorities(new SimpleGrantedAuthority(role)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/api/v1/courses/" + existing.courseId())
                            .with(jwt().authorities(new SimpleGrantedAuthority(role))))
                    .andExpect(status().isForbidden());
        }

        courseService.delete(existing.courseId());
    }

    @Test
    @DisplayName("Any authenticated user (including STUDENT) can read courses")
    void anyAuthenticatedUserCanReadCourses() throws Exception {
        CourseDto existing = courseService.create(new CreateCourseRequest(
                "Readable-Course-" + System.nanoTime(),
                "Public to authenticated users",
                new BigDecimal("15.00"),
                SubscriptionPackage.NONE
        ));

        mockMvc.perform(get("/api/v1/courses")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/courses/" + existing.courseId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(existing.courseId()))
                .andExpect(jsonPath("$.subscriptionPackage").value("NONE"));

        courseService.delete(existing.courseId());
    }
}
