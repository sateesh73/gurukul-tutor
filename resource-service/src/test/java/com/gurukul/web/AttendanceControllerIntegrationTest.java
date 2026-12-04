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
class AttendanceControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void managesCourseRosterOnlineOfflineAttendanceMonthlyMarksAndCalendarNotes() throws Exception {
        var teacherJwt = jwt()
                .jwt(j -> j.subject("teacher-1").claim("preferred_username", "ananya_teacher").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        var studentJwt = jwt()
                .jwt(j -> j.subject("student-1").claim("preferred_username", "aarav_student").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        // 1. Student registers in a course -> appears in attendance roster
        mockMvc.perform(post("/api/v1/attendance/roster")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courseId": "course-java-1",
                                  "courseTitle": "Java Fundamentals"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentUsername").value("aarav_student"))
                .andExpect(jsonPath("$.courseId").value("course-java-1"));

        // 2. Teacher marks ONLINE attendance on Dec 1 and OFFLINE attendance on Dec 2
        mockMvc.perform(post("/api/v1/attendance/records")
                        .with(teacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courseId": "course-java-1",
                                  "courseTitle": "Java Fundamentals",
                                  "sessionDate": "2026-12-01",
                                  "mode": "ONLINE",
                                  "entries": [
                                    { "studentUserId": "student-1", "studentUsername": "aarav_student", "status": "PRESENT", "remarks": "Active in chat" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mode").value("ONLINE"))
                .andExpect(jsonPath("$[0].status").value("PRESENT"));

        mockMvc.perform(post("/api/v1/attendance/records")
                        .with(teacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courseId": "course-java-1",
                                  "courseTitle": "Java Fundamentals",
                                  "sessionDate": "2026-12-02",
                                  "mode": "OFFLINE",
                                  "entries": [
                                    { "studentUserId": "student-1", "studentUsername": "aarav_student", "status": "ABSENT", "remarks": "Missed lab" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mode").value("OFFLINE"))
                .andExpect(jsonPath("$[0].status").value("ABSENT"));

        // 3. Monthly summary & marks calculation (1 present out of 2 = 50%, 5.0 / 10.0 marks)
        mockMvc.perform(get("/api/v1/attendance/monthly")
                        .param("courseId", "course-java-1")
                        .param("year", "2026")
                        .param("month", "12")
                        .param("maxMarks", "10")
                        .with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalSessions").value(2))
                .andExpect(jsonPath("$[0].presentCount").value(1))
                .andExpect(jsonPath("$[0].absentCount").value(1))
                .andExpect(jsonPath("$[0].attendancePercentage").value(50.0))
                .andExpect(jsonPath("$[0].suggestedMarks").value(5.0));

        // 4. Student cannot mark attendance
        mockMvc.perform(post("/api/v1/attendance/records")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courseId": "course-java-1",
                                  "sessionDate": "2026-12-03",
                                  "mode": "ONLINE",
                                  "entries": [
                                    { "studentUserId": "student-1", "studentUsername": "aarav_student", "status": "PRESENT" }
                                  ]
                                }
                                """))
                .andExpect(status().isForbidden());

        // 5. Calendar event with auto-linked Note (Notion Calendar + Notes integration)
        String calResp = mockMvc.perform(post("/api/v1/attendance/calendar")
                        .with(studentJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Spring Boot Live Session",
                                  "description": "Dependency Injection & REST",
                                  "eventDate": "2026-12-04",
                                  "startTime": "10:00",
                                  "endTime": "11:30",
                                  "eventType": "CLASS",
                                  "mode": "ONLINE",
                                  "courseId": "course-java-1",
                                  "courseTitle": "Java Fundamentals",
                                  "createLinkedNote": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkedNoteId").isNotEmpty())
                .andExpect(jsonPath("$.linkedNotePath").value("Java Fundamentals/2026-12-04-spring-boot-live-session.md"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String linkedNoteId = JsonPath.read(calResp, "$.linkedNoteId");

        // Verify the linked note is accessible in /api/v1/notes
        mockMvc.perform(get("/api/v1/notes/" + linkedNoteId).with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullPath").value("Java Fundamentals/2026-12-04-spring-boot-live-session.md"));
    }
}
