package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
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
class NotesControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesUserNotesFoldersCourseNotesAndFullPaths() throws Exception {
        var studentOne = jwt()
                .jwt(j -> j.subject("student-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        var studentTwo = jwt()
                .jwt(j -> j.subject("student-2").claim("preferred_username", "diya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        // 1. Create folder explicitly
        mockMvc.perform(post("/api/v1/notes/folders")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "folderPath": "online/java" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.folderPath").value("online/java"))
                .andExpect(jsonPath("$.userId").value("student-1"));

        // 2. Create note with fullPath "online/java/springboot.md"
        String createResp = mockMvc.perform(post("/api/v1/notes")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullPath": "online/java/springboot.md",
                                  "content": "<h1>Spring Boot</h1><p>Auto-configuration notes</p>"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullPath").value("online/java/springboot.md"))
                .andExpect(jsonPath("$.folderPath").value("online/java"))
                .andExpect(jsonPath("$.fileName").value("springboot.md"))
                .andExpect(jsonPath("$.userId").value("student-1"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String noteId = JsonPath.read(createResp, "$.noteId");

        // 3. Another user cannot access student-1's note
        mockMvc.perform(get("/api/v1/notes/" + noteId).with(studentTwo))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/notes").with(studentTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // 4. Create a course-specific note (auto-places under course title folder)
        mockMvc.perform(post("/api/v1/notes")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileName": "streams-cheatsheet",
                                  "content": "<p>Java Streams API</p>",
                                  "courseId": "course-101",
                                  "courseTitle": "Java Fundamentals"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullPath").value("Java Fundamentals/streams-cheatsheet.md"))
                .andExpect(jsonPath("$.folderPath").value("Java Fundamentals"))
                .andExpect(jsonPath("$.courseId").value("course-101"));

        // 5. Rename folder online/java -> backend/java and verify note fullPath updates
        mockMvc.perform(put("/api/v1/notes/folders")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "oldPath": "online/java", "newPath": "backend/java" }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notes/" + noteId).with(studentOne))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullPath").value("backend/java/springboot.md"))
                .andExpect(jsonPath("$.folderPath").value("backend/java"));

        // 6. Delete folder backend/java and verify note is removed
        mockMvc.perform(delete("/api/v1/notes/folders")
                        .param("folderPath", "backend/java")
                        .with(studentOne))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notes/" + noteId).with(studentOne))
                .andExpect(status().isNotFound());
    }
}
