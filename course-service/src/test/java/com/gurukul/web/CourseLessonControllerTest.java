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
import com.gurukul.dto.UpsertLessonRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Course Lesson CRUD & Video/Text Upload Tests")
class CourseLessonControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseService courseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private CourseDto course;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE TABLE course_batch_ids, courses CASCADE");
        course = courseService.create(1L, "teacher-1", new CreateCourseRequest(
                "Lesson CRUD Course",
                "Course with modules",
                new BigDecimal("49.00"),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "CS",
                "All",
                null,
                null,
                null,
                List.of(new CourseModuleDto("mod-1", "Module 1", 1, List.of()))
        ));
    }

    @Test
    @DisplayName("Should perform full CRUD on TEXT and VIDEO lessons including multipart video upload & replace")
    void shouldPerformLessonCrudAndVideoUpload() throws Exception {
        var teacher1Jwt = jwt().jwt(j -> j.subject("teacher-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));
        var studentJwt = jwt().jwt(j -> j.subject("student-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        var otherTeacherJwt = jwt().jwt(j -> j.subject("teacher-2").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        String basePath = "/api/v1/courses/" + course.courseId() + "/modules/mod-1/lessons";

        // 1. Create TEXT lesson
        UpsertLessonRequest textReq = new UpsertLessonRequest(
                "les-text-1", "Java Variables", LessonType.TEXT, 10, true,
                "# Variables\nA variable holds a value.", null);

        mockMvc.perform(post(basePath)
                        .with(teacher1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(textReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lessonId").value("les-text-1"))
                .andExpect(jsonPath("$.type").value("TEXT"))
                .andExpect(jsonPath("$.textContent").value("# Variables\nA variable holds a value."))
                .andExpect(jsonPath("$.contentType").value("text/markdown"));

        // Duplicate lessonId -> 409
        mockMvc.perform(post(basePath)
                        .with(teacher1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(textReq)))
                .andExpect(status().isConflict());

        // TEXT lesson without textContent -> 400
        UpsertLessonRequest invalidTextReq = new UpsertLessonRequest(
                null, "Empty Text", LessonType.TEXT, 5, false, "   ", null);
        mockMvc.perform(post(basePath)
                        .with(teacher1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidTextReq)))
                .andExpect(status().isBadRequest());

        // 2. Upload VIDEO lesson via multipart
        MockMultipartFile videoFile = new MockMultipartFile(
                "file", "intro.mp4", "video/mp4", "dummy-mp4-content".getBytes());

        String uploadResp = mockMvc.perform(multipart(basePath + "/upload")
                        .file(videoFile)
                        .param("title", "Video Intro")
                        .param("durationMinutes", "15")
                        .param("preview", "true")
                        .param("textContent", "Companion notes")
                        .with(teacher1Jwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("VIDEO"))
                .andExpect(jsonPath("$.title").value("Video Intro"))
                .andExpect(jsonPath("$.videoUrl").isNotEmpty())
                .andExpect(jsonPath("$.fileSizeBytes").value(17))
                .andReturn().getResponse().getContentAsString();

        LessonDto uploaded = objectMapper.readValue(uploadResp, LessonDto.class);

        // 3. Student can read lessons & single lesson
        mockMvc.perform(get(basePath).with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get(basePath + "/" + uploaded.lessonId()).with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(uploaded.lessonId()));

        // Student & unassigned teacher cannot mutate -> 403
        mockMvc.perform(delete(basePath + "/les-text-1").with(studentJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(basePath + "/les-text-1").with(otherTeacherJwt))
                .andExpect(status().isForbidden());

        // 4. Update TEXT lesson
        UpsertLessonRequest updateReq = new UpsertLessonRequest(
                "les-text-1", "Java Variables Updated", LessonType.TEXT, 12, false,
                "# Updated Notes", null);
        mockMvc.perform(put(basePath + "/les-text-1")
                        .with(teacher1Jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Java Variables Updated"))
                .andExpect(jsonPath("$.durationMinutes").value(12));

        // 5. Replace video on existing lesson
        MockMultipartFile newVideo = new MockMultipartFile(
                "file", "intro-v2.webm", "video/webm", "new-webm-bytes-here".getBytes());
        mockMvc.perform(multipart(basePath + "/" + uploaded.lessonId() + "/video")
                        .file(newVideo)
                        .with(teacher1Jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentType").value("video/webm"))
                .andExpect(jsonPath("$.fileSizeBytes").value(19));

        // 6. Delete lesson & verify 404 afterwards
        mockMvc.perform(delete(basePath + "/les-text-1").with(teacher1Jwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(basePath + "/les-text-1").with(teacher1Jwt))
                .andExpect(status().isNotFound());

        // Missing module -> 404
        mockMvc.perform(get("/api/v1/courses/" + course.courseId() + "/modules/missing/lessons")
                        .with(teacher1Jwt))
                .andExpect(status().isNotFound());
    }
}
