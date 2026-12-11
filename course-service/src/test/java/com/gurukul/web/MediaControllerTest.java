package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.course.LessonStorageService;
import com.gurukul.course.MediaUrlSigner;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("Media Controller Streaming & Signed URL Tests")
class MediaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CourseService courseService;

    @Autowired
    private LessonStorageService lessonStorageService;

    @Autowired
    private MediaUrlSigner mediaUrlSigner;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private CourseDto course;
    private String mediaPath;
    private byte[] videoBytes;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE TABLE course_batch_ids, courses CASCADE");
        videoBytes = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".getBytes(StandardCharsets.UTF_8);

        course = courseService.create(1L, "teacher-1", new CreateCourseRequest(
                "Media Stream Course",
                "Streaming",
                new BigDecimal("29.00"),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "CS",
                "All",
                null,
                null,
                null,
                List.of(new CourseModuleDto("m1", "Mod 1", 1, List.of(
                        new LessonDto("les-vid", "Video Lesson", LessonType.VIDEO, 10, true)
                )))
        ));

        MockMultipartFile file = new MockMultipartFile("file", "lecture.mp4", "video/mp4", videoBytes);
        LessonStorageService.StoredVideo stored = lessonStorageService.storeVideo(1L, course.courseId(), "les-vid", file);
        mediaPath = stored.videoUrl();
    }

    @Test
    @DisplayName("Should stream full and byte-range video for valid signed URL and reject invalid/expired signatures")
    void shouldStreamWithSignedUrlAndRejectInvalidSignatures() throws Exception {
        String signedUrl = mediaUrlSigner.sign(mediaPath);

        // Full video fetch without JWT using signed URL
        mockMvc.perform(get(signedUrl))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(content().bytes(videoBytes));

        // Partial byte-range fetch (bytes 0-9 -> 10 bytes)
        mockMvc.perform(get(signedUrl)
                        .header(HttpHeaders.RANGE, "bytes=0-9"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-9/" + videoBytes.length))
                .andExpect(content().bytes("0123456789".getBytes(StandardCharsets.UTF_8)));

        // Tampered signature -> 403
        mockMvc.perform(get(mediaPath + "?expires=" + (Instant.now().getEpochSecond() + 600) + "&sig=tampered"))
                .andExpect(status().isForbidden());

        // Expired signature -> 403
        String expiredUrl = mediaUrlSigner.sign(mediaPath, Instant.now().getEpochSecond() - 60);
        mockMvc.perform(get(expiredUrl))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should require authentication for unsigned media URLs and enforce company isolation")
    void shouldRequireAuthAndEnforceCompanyBoundaryForUnsignedMedia() throws Exception {
        // Unsigned + unauthenticated -> 401
        mockMvc.perform(get(mediaPath))
                .andExpect(status().isUnauthorized());

        // Same company student -> 200 and Range 206
        var sameCompanyStudent = jwt().jwt(j -> j.subject("stu-1").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        mockMvc.perform(get(mediaPath).with(sameCompanyStudent))
                .andExpect(status().isOk())
                .andExpect(content().bytes(videoBytes));

        mockMvc.perform(get(mediaPath).with(sameCompanyStudent)
                        .header(HttpHeaders.RANGE, "bytes=10-15"))
                .andExpect(status().isPartialContent())
                .andExpect(content().bytes("ABCDEF".getBytes(StandardCharsets.UTF_8)));

        // Cross-company student -> 403
        var otherCompanyStudent = jwt().jwt(j -> j.subject("stu-2").claim("company_id", 2L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));
        mockMvc.perform(get(mediaPath).with(otherCompanyStudent))
                .andExpect(status().isForbidden());
    }
}
