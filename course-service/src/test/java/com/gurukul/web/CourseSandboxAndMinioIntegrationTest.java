package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.storage.MinioCourseStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CourseSandboxAndMinioIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MinioCourseStorageService minioStorage;

    @Test
    void storesCourseAssetsInMinioTestcontainerAndExposesCourseSandbox() throws Exception {
        byte[] payload = "Course Syllabus PDF Content".getBytes(StandardCharsets.UTF_8);
        var uri = minioStorage.uploadObject(
                "1/java-101/syllabus.txt",
                new ByteArrayInputStream(payload),
                payload.length,
                "text/plain");
        assertTrue(uri.isPresent());
        assertTrue(uri.get().startsWith("minio://"));

        var loaded = minioStorage.loadObject("1/java-101/syllabus.txt");
        assertTrue(loaded.isPresent());
        assertEquals("Course Syllabus PDF Content",
                new String(loaded.get().getInputStream().readAllBytes(), StandardCharsets.UTF_8));

        var presigned = minioStorage.getPresignedDownloadUrl("1/java-101/syllabus.txt", 10);
        assertTrue(presigned.isPresent());
        assertTrue(presigned.get().contains("syllabus.txt"));

        var studentJwt = jwt()
                .jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(get("/api/v1/courses/sandbox/languages").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(post("/api/v1/courses/sandbox/run")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "language": "python",
                                  "sourceCode": "print('ok')",
                                  "expectedOutput": "ok"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SANDBOX_DISABLED"));
    }
}
