package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ClassroomStudioAndSandboxIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void issuesRoleScopedWhiteboardAndVideoTokensAndExposesCodeSandbox() throws Exception {
        var teacherJwt = jwt()
                .jwt(j -> j.subject("tch-1").claim("preferred_username", "ananya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        var studentJwt = jwt()
                .jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        mockMvc.perform(get("/api/v1/studio/whiteboard").param("roomId", "java-batch").with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("moderator"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.wboUrl").isNotEmpty());

        mockMvc.perform(get("/api/v1/studio/whiteboard").param("roomId", "java-batch").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("editor"));

        mockMvc.perform(get("/api/v1/studio/video").param("roomName", "doubt-room").with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderator").value(true))
                .andExpect(jsonPath("$.jwt").isNotEmpty());

        mockMvc.perform(get("/api/v1/studio/video").param("roomName", "doubt-room").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moderator").value(false));

        mockMvc.perform(get("/api/v1/sandbox/languages").with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(post("/api/v1/sandbox/run")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "language": "java",
                                  "sourceCode": "public class Main { public static void main(String[] a) { System.out.println(42); } }",
                                  "expectedOutput": "42"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SANDBOX_DISABLED"));

        // Pair Whiteboard -> Course & Notes
        mockMvc.perform(post("/api/v1/studio/whiteboard/save-to-note")
                        .with(teacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "roomId": "java-batch",
                                  "courseId": "c1",
                                  "courseTitle": "Java Fundamentals",
                                  "summary": "Architecture diagram from doubt session"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.folderPath").value("Java Fundamentals"))
                .andExpect(jsonPath("$.courseId").value("c1"));
    }
}
