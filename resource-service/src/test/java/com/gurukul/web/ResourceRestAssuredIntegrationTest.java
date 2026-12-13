package com.gurukul.web;

import com.gurukul.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ResourceRestAssuredIntegrationTest.TestJwtConfig.class})
class ResourceRestAssuredIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MongoTemplate mongoTemplate;

    private RestAssuredApiClient client;
    private String teacherToken;
    private String studentToken;
    private static final Map<String, String> STAFF_HEADERS = Map.of("X-Access-Context", "TEACHER");

    @BeforeEach
    void setUp() {
        client = new RestAssuredApiClient(port);
        teacherToken = RestAssuredApiClient.tokenFor("teacher1", 1L, "TEACHER");
        studentToken = RestAssuredApiClient.tokenFor("student1", 1L, "STUDENT");
    }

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
    void resourceNotesMaterialsAndSearchEndpointsWorkEndToEnd() {
        client.get("/api/v1/resources", null)
                .then()
                .statusCode(401);

        // Resources CRUD
        String resourceId = client.post("/api/v1/resources",
                        Map.of(
                                "title", "Physics Formula Sheet",
                                "description", "Revision sheet",
                                "toolType", "NOTES",
                                "productCode", "NOTES",
                                "subscriptionPackage", "SILVER",
                                "targetAudience", "STUDENT",
                                "price", 9.99,
                                "sellable", true,
                                "payload", Map.of("pages", 12)),
                        teacherToken)
                .then()
                .statusCode(201)
                .body("resourceId", notNullValue())
                .extract()
                .path("resourceId");

        client.get("/api/v1/resources", teacherToken).then().statusCode(200);
        client.get("/api/v1/resources/" + resourceId, teacherToken).then().statusCode(200);
        client.put("/api/v1/resources/" + resourceId,
                        Map.of(
                                "title", "Physics Formula Sheet v2",
                                "description", "Updated sheet",
                                "toolType", "NOTES",
                                "productCode", "NOTES",
                                "subscriptionPackage", "SILVER",
                                "targetAudience", "STUDENT",
                                "price", 12.99,
                                "sellable", true,
                                "payload", Map.of("pages", 14)),
                        teacherToken)
                .then()
                .statusCode(200);

        // Notes & Folders & Materials
        client.post("/api/v1/notes/folders",
                        Map.of("folderPath", "java/core", "courseId", "course-1", "courseTitle", "Spring Boot"),
                        teacherToken)
                .then()
                .statusCode(201);

        client.put("/api/v1/notes/folders",
                        Map.of("oldPath", "java/core", "newPath", "java/basics"),
                        teacherToken)
                .then()
                .statusCode(200);

        String noteId = client.post("/api/v1/notes",
                        Map.of(
                                "fileName", "spring-boot.md",
                                "folderPath", "java/basics",
                                "courseId", "course-1",
                                "courseTitle", "Spring Boot",
                                "content", "# Spring Boot Notes",
                                "visibility", "PUBLIC"),
                        teacherToken,
                        STAFF_HEADERS)
                .then()
                .statusCode(201)
                .body("noteId", notNullValue())
                .extract()
                .path("noteId");

        client.get("/api/v1/notes", teacherToken).then().statusCode(200).body("size()", greaterThanOrEqualTo(1));
        client.get("/api/v1/notes/" + noteId, teacherToken).then().statusCode(200);
        client.put("/api/v1/notes/" + noteId,
                        Map.of("content", "# Updated Spring Boot Notes"),
                        teacherToken)
                .then()
                .statusCode(200);

        String materialId = client.postMultipart(
                        "/api/v1/notes/materials",
                        teacherToken,
                        STAFF_HEADERS,
                        "file",
                        "syllabus.md",
                        "# Course Syllabus".getBytes(StandardCharsets.UTF_8),
                        "text/markdown",
                        Map.of("courseId", "course-1", "title", "Syllabus"))
                .then()
                .statusCode(201)
                .body("materialId", notNullValue())
                .extract()
                .path("materialId");

        client.get("/api/v1/notes/materials?courseId=course-1", studentToken).then().statusCode(200);
        client.get("/api/v1/notes/materials/" + materialId + "/download", studentToken).then().statusCode(200);

        // Search
        client.get("/api/v1/search?q=Spring", studentToken).then().statusCode(200);

        // Cleanup
        client.delete("/api/v1/notes/materials/" + materialId, teacherToken, STAFF_HEADERS).then().statusCode(204);
        client.delete("/api/v1/notes/" + noteId, teacherToken).then().statusCode(204);
        client.delete("/api/v1/notes/folders?folderPath=java/basics", teacherToken).then().statusCode(204);
        client.delete("/api/v1/resources/" + resourceId, teacherToken).then().statusCode(204);
    }

    @Test
    void attendanceCalendarSlotsChatStudioSandboxAndNotificationsWorkEndToEnd() {
        // Attendance & Calendar & Slots
        client.post("/api/v1/attendance/roster",
                        Map.of(
                                "courseId", "course-1",
                                "courseTitle", "Spring Boot",
                                "studentUserId", "student1",
                                "studentUsername", "student1",
                                "enrolledVia", "MANUAL"),
                        studentToken)
                .then()
                .statusCode(201);

        client.get("/api/v1/attendance/roster?courseId=course-1", teacherToken)
                .then()
                .statusCode(200)
                .body("size()", greaterThanOrEqualTo(1));

        LocalDate today = LocalDate.now();
        client.post("/api/v1/attendance/records",
                        Map.of(
                                "courseId", "course-1",
                                "courseTitle", "Spring Boot",
                                "sessionDate", today.toString(),
                                "mode", "ONLINE",
                                "entries", List.of(Map.of(
                                        "studentUserId", "student1",
                                        "studentUsername", "student1",
                                        "status", "PRESENT",
                                        "remarks", "On time"))),
                        teacherToken,
                        STAFF_HEADERS)
                .then()
                .statusCode(200);

        client.get("/api/v1/attendance/records?courseId=course-1&sessionDate=" + today, teacherToken)
                .then()
                .statusCode(200);

        client.get("/api/v1/attendance/monthly?courseId=course-1&year=" + today.getYear() + "&month=" + today.getMonthValue(),
                        teacherToken)
                .then()
                .statusCode(200);

        String eventId = client.post("/api/v1/attendance/calendar",
                        Map.of(
                                "title", "Live Doubt Session",
                                "description", "Q&A",
                                "eventDate", today.toString(),
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "eventType", "CLASS",
                                "mode", "ONLINE",
                                "courseId", "course-1",
                                "courseTitle", "Spring Boot"),
                        teacherToken)
                .then()
                .statusCode(201)
                .body("eventId", notNullValue())
                .extract()
                .path("eventId");

        client.get("/api/v1/attendance/calendar", teacherToken).then().statusCode(200);
        client.put("/api/v1/attendance/calendar/" + eventId,
                        Map.of(
                                "title", "Updated Doubt Session",
                                "description", "Q&A Updated",
                                "eventDate", today.toString(),
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "eventType", "CLASS",
                                "mode", "ONLINE",
                                "courseId", "course-1"),
                        teacherToken)
                .then()
                .statusCode(200);

        client.post("/api/v1/attendance/calendar/" + eventId + "/note", null, teacherToken)
                .then()
                .statusCode(200);

        String slotId = client.post("/api/v1/attendance/slots",
                        Map.of(
                                "courseId", "course-1",
                                "courseTitle", "Spring Boot",
                                "slotDate", today.plusDays(1).toString(),
                                "startTime", "14:00",
                                "endTime", "14:30",
                                "topic", "Office hours"),
                        teacherToken,
                        STAFF_HEADERS)
                .then()
                .statusCode(201)
                .body("slotId", notNullValue())
                .extract()
                .path("slotId");

        client.get("/api/v1/attendance/slots", studentToken).then().statusCode(200);
        client.post("/api/v1/attendance/slots/" + slotId + "/book", null, studentToken).then().statusCode(200);

        client.delete("/api/v1/attendance/calendar/" + eventId, teacherToken).then().statusCode(204);
        client.delete("/api/v1/attendance/roster?courseId=course-1&studentUserId=student1", teacherToken, STAFF_HEADERS)
                .then()
                .statusCode(204);

        // Chat
        client.get("/api/v1/chat/session", teacherToken).then().statusCode(200);
        String roomId = client.post("/api/v1/chat/rooms",
                        Map.of(
                                "name", "Study Group",
                                "roomType", "STUDY_GROUP",
                                "courseId", "course-1",
                                "memberUsernames", List.of("student1")),
                        teacherToken)
                .then()
                .statusCode(201)
                .body("roomId", notNullValue())
                .extract()
                .path("roomId");

        client.post("/api/v1/chat/rooms/course?courseId=course-1&courseTitle=Spring", null, teacherToken)
                .then()
                .statusCode(200);
        client.get("/api/v1/chat/rooms", studentToken).then().statusCode(200);
        client.post("/api/v1/chat/rooms/" + roomId + "/join", null, studentToken).then().statusCode(200);
        client.post("/api/v1/chat/rooms/" + roomId + "/messages",
                        Map.of("content", "Hello teacher!"),
                        studentToken)
                .then()
                .statusCode(201);
        client.get("/api/v1/chat/rooms/" + roomId + "/messages", studentToken).then().statusCode(200);

        // Studio (Whiteboard & Video) + Sandbox
        client.get("/api/v1/studio/whiteboard?room=doubt-1", teacherToken).then().statusCode(200);
        client.get("/api/v1/studio/video?room=doubt-1", teacherToken).then().statusCode(200);
        client.put("/api/v1/studio/whiteboard/state?room=doubt-1",
                        Map.of("strokes", List.of(Map.of("type", "line"))),
                        teacherToken)
                .then()
                .statusCode(200);
        client.get("/api/v1/studio/whiteboard/state?room=doubt-1", studentToken).then().statusCode(200);
        client.post("/api/v1/studio/whiteboard/save-to-note",
                        Map.of("room", "doubt-1", "title", "Board Snapshot"),
                        teacherToken)
                .then()
                .statusCode(201);
        client.post("/api/v1/studio/video/join",
                        Map.of("roomName", "doubt-1", "peerId", "teacher1"),
                        teacherToken)
                .then()
                .statusCode(200);
        client.post("/api/v1/studio/video/signal",
                        Map.of(
                                "roomName", "doubt-1",
                                "fromPeerId", "teacher1",
                                "toPeerId", "student1",
                                "type", "offer",
                                "payload", "{\"sdp\":\"v=0\"}"),
                        teacherToken)
                .then()
                .statusCode(202);
        client.get("/api/v1/studio/video/signals?roomName=doubt-1&peerId=student1", studentToken)
                .then()
                .statusCode(200);
        client.post("/api/v1/studio/video/leave",
                        Map.of("roomName", "doubt-1", "peerId", "teacher1"),
                        teacherToken)
                .then()
                .statusCode(204);

        client.get("/api/v1/sandbox/languages", studentToken).then().statusCode(200);
        client.post("/api/v1/sandbox/run",
                        Map.of("languageId", 62, "sourceCode", "public class Main {}"),
                        studentToken)
                .then()
                .statusCode(200);

        // Notifications
        client.get("/api/v1/notifications", studentToken).then().statusCode(200);
        client.post("/api/v1/notifications/read-all", null, studentToken).then().statusCode(204);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJwtConfig {

        @Bean
        @Primary
        JwtDecoder restAssuredResourceJwtDecoder() {
            return token -> {
                String username = "teacher1";
                long companyId = 1L;
                List<String> roles = List.of("TEACHER");
                if (token != null && token.startsWith("test-jwt.")) {
                    String decoded = new String(
                            Base64.getUrlDecoder().decode(token.substring("test-jwt.".length())),
                            StandardCharsets.UTF_8
                    );
                    String[] parts = decoded.split("\\|", 3);
                    if (parts.length == 3) {
                        username = parts[0];
                        companyId = Long.parseLong(parts[1]);
                        roles = Arrays.asList(parts[2].split(","));
                    }
                }
                Map<String, Object> claims = new HashMap<>();
                claims.put("sub", username);
                claims.put("preferred_username", username);
                claims.put("email", username + "@gurukul.com");
                claims.put("company_id", companyId);
                claims.put("roles", roles);
                claims.put("realm_access", Map.of("roles", roles));
                return new Jwt(
                        token,
                        Instant.now(),
                        Instant.now().plusSeconds(3600),
                        Map.of("alg", "none"),
                        claims
                );
            };
        }
    }
}
