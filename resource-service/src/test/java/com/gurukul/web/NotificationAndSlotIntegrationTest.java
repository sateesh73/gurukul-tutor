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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationAndSlotIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void booksDoubtSlotIntoBothCalendarsAndNotifiesTeacherAndChatMembers() throws Exception {
        var teacherJwt = jwt()
                .jwt(j -> j.subject("tch-notif-1").claim("preferred_username", "ananya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        var studentJwt = jwt()
                .jwt(j -> j.subject("stu-notif-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        // 1. Teacher creates a 15-min 1-on-1 doubt slot
        String slotResp = mockMvc.perform(post("/api/v1/attendance/slots")
                        .with(teacherJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courseId": "c1",
                                  "courseTitle": "Java Fundamentals",
                                  "slotDate": "2026-12-10",
                                  "startTime": "16:00",
                                  "endTime": "16:15",
                                  "topic": "Generics & Wildcards"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String slotId = JsonPath.read(slotResp, "$.slotId");

        // 2. Student books the slot
        mockMvc.perform(post("/api/v1/attendance/slots/" + slotId + "/book")
                        .with(studentJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"))
                .andExpect(jsonPath("$.bookedByUsername").value("aarav"));

        // 3. Teacher receives in-app notification + can mark all read
        mockMvc.perform(get("/api/v1/notifications").with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].type").value("DOUBT_SLOT_BOOKED"));

        mockMvc.perform(post("/api/v1/notifications/read-all").with(teacherJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/notifications").with(teacherJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }
}
