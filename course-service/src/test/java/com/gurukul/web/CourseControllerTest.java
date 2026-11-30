package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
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
    @DisplayName("Access levels 1 (ADMIN), 2 (ASSOCIATE), 3 (TEACHER) can create, update, and delete courses in their company")
    void privilegedUsersCanMutateCourses() throws Exception {
        for (String role : new String[]{"ROLE_ADMIN", "ROLE_ASSOCIATE", "ROLE_TEACHER"}) {
            var userJwt = jwt().jwt(j -> j.claim("company_id", 1L))
                    .authorities(new SimpleGrantedAuthority(role));

            CreateCourseRequest createReq = new CreateCourseRequest(
                    "Course-" + role + "-" + System.nanoTime(),
                    "Description",
                    new BigDecimal("45.00"),
                    SubscriptionPackage.GOLD
            );

            String responseJson = mockMvc.perform(post("/api/v1/courses")
                            .with(userJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(createReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.companyId").value(1))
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
                            .with(userJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.subscriptionPackage").value("PLATINUM"));

            mockMvc.perform(delete("/api/v1/courses/" + created.courseId())
                            .with(userJwt))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    @DisplayName("Access levels 4 (STUDENT) and 5 (TEMP) cannot create, update, or delete courses")
    void lowPrivilegeUsersCannotMutateCourses() throws Exception {
        CourseDto existing = courseService.create(1L, new CreateCourseRequest(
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
            var userJwt = jwt().jwt(j -> j.claim("company_id", 1L))
                    .authorities(new SimpleGrantedAuthority(role));

            mockMvc.perform(post("/api/v1/courses")
                            .with(userJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/v1/courses/" + existing.courseId())
                            .with(userJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(delete("/api/v1/courses/" + existing.courseId())
                            .with(userJwt))
                    .andExpect(status().isForbidden());
        }

        courseService.delete(1L, existing.courseId());
    }

    @Test
    @DisplayName("Users from another company cannot access or mutate courses created by company 1")
    void crossCompanyAccessIsForbidden() throws Exception {
        CourseDto company1Course = courseService.create(1L, new CreateCourseRequest(
                "Company1-Course-" + System.nanoTime(),
                "Company 1 only",
                new BigDecimal("20.00"),
                SubscriptionPackage.NONE
        ));

        var company2Student = jwt().jwt(j -> j.claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        var company2Admin = jwt().jwt(j -> j.claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        mockMvc.perform(get("/api/v1/courses/" + company1Course.courseId()).with(company2Student))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/courses/" + company1Course.courseId()).with(company2Admin))
                .andExpect(status().isForbidden());

        courseService.delete(1L, company1Course.courseId());
    }

    @Test
    @DisplayName("Any authenticated user within the same company (including STUDENT) can read courses")
    void anyAuthenticatedUserInCompanyCanReadCourses() throws Exception {
        CourseDto existing = courseService.create(1L, new CreateCourseRequest(
                "Readable-Course-" + System.nanoTime(),
                "Public to company users",
                new BigDecimal("15.00"),
                SubscriptionPackage.NONE
        ));

        var company1Student = jwt().jwt(j -> j.claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(get("/api/v1/courses").with(company1Student))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/courses/" + existing.courseId()).with(company1Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseId").value(existing.courseId()))
                .andExpect(jsonPath("$.companyId").value(1))
                .andExpect(jsonPath("$.subscriptionPackage").value("NONE"));

        courseService.delete(1L, existing.courseId());
    }

    @Test
    @DisplayName("Draft courses are hidden from students until published by staff")
    void shouldHideDraftCoursesFromStudentsUntilPublished() throws Exception {
        CourseDto draft = courseService.create(1L, "teacher-1", new CreateCourseRequest(
                "Draft-Course-" + System.nanoTime(),
                "Not yet published",
                new BigDecimal("30.00"),
                SubscriptionPackage.GOLD,
                CourseStatus.DRAFT,
                "Math",
                "JEE Batch",
                null,
                null
        ));

        var studentJwt = jwt().jwt(j -> j.claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        var teacherJwt = jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        mockMvc.perform(get("/api/v1/courses/" + draft.courseId()).with(studentJwt))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/courses/" + draft.courseId()).with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        mockMvc.perform(patch("/api/v1/courses/" + draft.courseId() + "/status")
                        .param("status", "PUBLISHED")
                        .with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(get("/api/v1/courses/" + draft.courseId()).with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        courseService.delete(1L, draft.courseId());
    }

    @Test
    @DisplayName("Should filter by batchId and enforce instructor scoping for TEACHER while ADMIN can manage any")
    void shouldEnforceBatchFilterAndInstructorScoping() throws Exception {
        var teacher1Jwt = jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));
        var teacher2Jwt = jwt().jwt(j -> j.subject("teacher-2").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));
        var adminJwt = jwt().jwt(j -> j.subject("admin-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

        CourseDto batchCourse = courseService.create(1L, "teacher-1", new CreateCourseRequest(
                "Batch-Course-" + System.nanoTime(),
                "Batch 10A",
                new BigDecimal("40.00"),
                SubscriptionPackage.SILVER,
                CourseStatus.PUBLISHED,
                "Math",
                "Class 10",
                null,
                java.util.Set.of("Class-10-A"),
                null,
                null
        ));

        // Batch filter
        mockMvc.perform(get("/api/v1/courses").param("batchId", "Class-10-A").with(teacher1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseId").value(batchCourse.courseId()));

        // Teacher-2 is not assigned -> 403 on update/delete
        CreateCourseRequest updateReq = new CreateCourseRequest("Hijack", "No", new BigDecimal("1.00"), SubscriptionPackage.NONE);
        mockMvc.perform(put("/api/v1/courses/" + batchCourse.courseId())
                        .with(teacher2Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isForbidden());

        // Course with empty instructorIds denies ROLE_TEACHER while ADMIN can still manage
        CourseDto unassignedCourse = courseService.create(1L, new CreateCourseRequest(
                "Unassigned-Course-" + System.nanoTime(),
                "No assigned instructors",
                new BigDecimal("15.00"),
                SubscriptionPackage.NONE
        ));
        mockMvc.perform(put("/api/v1/courses/" + unassignedCourse.courseId())
                        .with(teacher1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/courses/" + unassignedCourse.courseId()).with(adminJwt))
                .andExpect(status().isNoContent());

        // Admin can update and delete
        mockMvc.perform(delete("/api/v1/courses/" + batchCourse.courseId()).with(adminJwt))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Company student can access lesson content while cross-company student is forbidden")
    void shouldGateLessonContentAccess() throws Exception {
        CourseDto gatedCourse = courseService.create(1L, "teacher-1", new CreateCourseRequest(
                "Gated-Course-" + System.nanoTime(),
                "Media gate",
                new BigDecimal("49.00"),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "CS",
                "All",
                null,
                null,
                null,
                java.util.List.of(new CourseModuleDto("m1", "Mod 1", 1, java.util.List.of(
                        new LessonDto("l-preview", "Free Preview", LessonType.VIDEO, 5, true)
                )))
        ));

        var company1Student = jwt().jwt(j -> j.subject("student-gate").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        var company2Student = jwt().jwt(j -> j.subject("student-other").claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(get("/api/v1/courses/" + gatedCourse.courseId() + "/lessons/l-preview/content")
                        .with(company1Student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value(true))
                .andExpect(jsonPath("$.accessUrl").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("expires="),
                        org.hamcrest.Matchers.containsString("sig="))));

        mockMvc.perform(get("/api/v1/courses/" + gatedCourse.courseId() + "/lessons/l-preview/content")
                        .with(company2Student))
                .andExpect(status().isForbidden());

        courseService.delete(1L, gatedCourse.courseId());
    }
}
