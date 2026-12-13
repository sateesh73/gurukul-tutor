package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotesControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @AfterEach
    void cleanTestContainerDatabase() {
        for (String collection : mongoTemplate.getCollectionNames()) {
            mongoTemplate.dropCollection(collection);
        }
    }

    @AfterAll
    static void cleanTempUploads() throws IOException {
        Path tempUploads = Path.of(System.getProperty("java.io.tmpdir"), "gurukul-resource-materials-test");
        if (Files.exists(tempUploads)) {
            try (var walk = Files.walk(tempUploads)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                });
            }
        }
    }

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
                .andExpect(jsonPath("$[?(@.noteId == '" + noteId + "')]").isEmpty());

        var teacherOne = jwt()
                .jwt(j -> j.subject("teacher-1").claim("preferred_username", "ananya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        // 4. Students cannot create course-wide or PUBLIC notes (403 Forbidden)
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
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/notes")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileName": "public-attempt",
                                  "content": "<p>Attempt</p>",
                                  "visibility": "PUBLIC"
                                }
                                """))
                .andExpect(status().isForbidden());

        // 4b. Teacher creates a PUBLIC course note -> visible to students in that course
        String teacherNoteResp = mockMvc.perform(post("/api/v1/notes")
                        .with(teacherOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileName": "streams-cheatsheet",
                                  "content": "<p>Java Streams API</p>",
                                  "courseId": "course-101",
                                  "courseTitle": "Java Fundamentals",
                                  "visibility": "PUBLIC"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullPath").value("Java Fundamentals/streams-cheatsheet.md"))
                .andExpect(jsonPath("$.folderPath").value("Java Fundamentals"))
                .andExpect(jsonPath("$.courseId").value("course-101"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String teacherNoteId = JsonPath.read(teacherNoteResp, "$.noteId");

        // StudentTwo can read the teacher's PUBLIC course note, while still unable to see studentOne's PERSONAL note
        mockMvc.perform(get("/api/v1/notes/" + teacherNoteId).with(studentTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));

        mockMvc.perform(get("/api/v1/notes").param("courseId", "course-101").with(studentTwo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].noteId").value(teacherNoteId));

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

    @Test
    void allowsTeacherToUploadCourseMaterialsAndStudentsToDownloadAndSearch() throws Exception {
        var teacherJwt = jwt()
                .jwt(j -> j.subject("tch-1").claim("preferred_username", "ananya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        var studentJwt = jwt()
                .jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        MockMultipartFile mdFile = new MockMultipartFile(
                "file",
                "trigonometry-formulas.md",
                "text/markdown",
                "# Trigonometry\nSine, Cosine, Tangent identities".getBytes()
        );

        // Student cannot upload course materials
        mockMvc.perform(multipart("/api/v1/notes/materials")
                        .file(mdFile)
                        .param("courseId", "math-101")
                        .param("courseTitle", "Mathematics")
                        .param("title", "Trigonometry Handout")
                        .with(studentJwt))
                .andExpect(status().isForbidden());

        // Teacher uploads Markdown/PDF course material
        String uploadResp = mockMvc.perform(multipart("/api/v1/notes/materials")
                        .file(mdFile)
                        .param("courseId", "math-101")
                        .param("courseTitle", "Mathematics")
                        .param("title", "Trigonometry Handout")
                        .param("description", "Exam formula sheet")
                        .with(teacherJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("trigonometry-formulas.md"))
                .andExpect(jsonPath("$.title").value("Trigonometry Handout"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String materialId = JsonPath.read(uploadResp, "$.materialId");

        // Student lists & downloads the material
        mockMvc.perform(get("/api/v1/notes/materials")
                        .param("courseId", "math-101")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].materialId").value(materialId));

        mockMvc.perform(get("/api/v1/notes/materials/" + materialId + "/download")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(content().string("# Trigonometry\nSine, Cosine, Tangent identities"));

        // Student searches via /api/v1/search (Meilisearch or MongoDB fallback)
        mockMvc.perform(get("/api/v1/search")
                        .param("q", "Trigonometry")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hits[0].type").value("MATERIAL"))
                .andExpect(jsonPath("$.hits[0].title").value("Trigonometry Handout"));
    }
}
