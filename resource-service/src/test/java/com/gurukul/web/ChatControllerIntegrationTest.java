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
class ChatControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void supportsCourseGroupChatAndPrivateStudyGroupUserIsolation() throws Exception {
        var studentOne = jwt()
                .jwt(j -> j.subject("stu-1").claim("preferred_username", "aarav").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        var teacher = jwt()
                .jwt(j -> j.subject("tch-1").claim("preferred_username", "ananya").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_TEACHER"));

        var outsider = jwt()
                .jwt(j -> j.subject("stu-2").claim("preferred_username", "rohan").claim("company_id", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_STUDENT"));

        // 0. Verify Rocket.Chat SSO session from Testcontainer
        mockMvc.perform(get("/api/v1/chat/session").with(studentOne))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rocketChatEnabled").value(true))
                .andExpect(jsonPath("$.loginToken").value("rc-token-aarav"))
                .andExpect(jsonPath("$.username").value("aarav"));

        // 1. Course discussion room: student asks doubt, teacher answers
        String courseRoomResp = mockMvc.perform(post("/api/v1/chat/rooms/course")
                        .param("courseId", "course-spring-1")
                        .param("courseTitle", "Spring Boot Mastery")
                        .with(studentOne))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomType").value("COURSE_DISCUSSION"))
                .andExpect(jsonPath("$.rocketChatRoomId").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String courseRoomId = JsonPath.read(courseRoomResp, "$.roomId");

        // Validation error handled cleanly by GlobalExceptionHandler
        mockMvc.perform(post("/api/v1/chat/rooms/" + courseRoomId + "/messages")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "content": "" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.content").isNotEmpty());

        mockMvc.perform(post("/api/v1/chat/rooms/" + courseRoomId + "/messages")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "content": "How does @SpringBootApplication work?" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderUsername").value("aarav"))
                .andExpect(jsonPath("$.senderRole").value("STUDENT"));

        mockMvc.perform(post("/api/v1/chat/rooms/" + courseRoomId + "/messages")
                        .with(teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "content": "It combines @Configuration, @EnableAutoConfiguration, and @ComponentScan." }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderRole").value("TEACHER"));

        mockMvc.perform(get("/api/v1/chat/rooms/" + courseRoomId + "/messages").with(studentOne))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 2. Private Study Group: user-level separation
        String groupResp = mockMvc.perform(post("/api/v1/chat/rooms")
                        .with(studentOne)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Java Exam Prep",
                                  "roomType": "STUDY_GROUP",
                                  "memberUsernames": ["ananya"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roomType").value("STUDY_GROUP"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String groupId = JsonPath.read(groupResp, "$.roomId");

        // Outsider cannot read private study group messages
        mockMvc.perform(get("/api/v1/chat/rooms/" + groupId + "/messages").with(outsider))
                .andExpect(status().isForbidden());

        // Invited member (teacher) CAN read and post in the study group
        mockMvc.perform(post("/api/v1/chat/rooms/" + groupId + "/messages")
                        .with(teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "content": "Let us review Streams at 6 PM." }
                                """))
                .andExpect(status().isCreated());
    }
}
