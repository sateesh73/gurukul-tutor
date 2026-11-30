package com.gurukul.authservice.web;

import com.gurukul.authservice.BaseIntegrationTest;
import com.gurukul.authservice.dto.CreateUserRequest;
import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.user.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@DisplayName("Auth Controller Tests with Testcontainers")
class AuthControllerTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Test
    @DisplayName("GET /api/v1/auth/me - Should reject unauthenticated requests with 401 Unauthorized")
    void shouldReturnUnauthorizedWithoutJwt() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required. Please provide a valid JWT token."));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me - Should return current administrator profile with valid JWT claims")
    void shouldReturnCurrentUserWithJwt() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j
                                .claim("preferred_username", "sateesh")
                                .claim("email", "sateesh@gurukul.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("sateesh"))
                .andExpect(jsonPath("$.email").value("sateesh@gurukul.com"))
                .andExpect(jsonPath("$.access").value("ADMIN"));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me - Should resolve user case-insensitively by preferred_username")
    void shouldResolveUserCaseInsensitively() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j.claim("preferred_username", "SATEESH"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("sateesh"))
                .andExpect(jsonPath("$.access").value("ADMIN"));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me - Should fallback to email claim via findByEmail")
    void shouldFallbackToEmailClaim() throws Exception {
        userService.create(new CreateUserRequest(
                "me.email.user", "me.email.user@gurukul.com", "Secret@123", 1L, "TEACHER"
        ));

        mockMvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j
                                .subject("kc-uuid-email-fallback")
                                .claim("preferred_username", "different.kc.alias")
                                .claim("email", "ME.EMAIL.USER@GURUKUL.COM"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("me.email.user"))
                .andExpect(jsonPath("$.access").value("TEACHER"));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me - Should completely ignore spoofed X-User-Id header")
    void shouldIgnoreXUserIdHeader() throws Exception {
        UserDto teacher = userService.create(new CreateUserRequest(
                "alice.teacher", "alice.teacher@gurukul.com", "Secret@123", 1L, "TEACHER"
        ));

        // Caller authenticated as alice.teacher sends X-User-Id: 1 (sateesh) -> must still return alice.teacher
        mockMvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j.claim("preferred_username", "alice.teacher")))
                        .header("X-User-Id", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(teacher.userId()))
                .andExpect(jsonPath("$.username").value("alice.teacher"))
                .andExpect(jsonPath("$.access").value("TEACHER"));

        // Unknown JWT subject with X-User-Id: 1 -> must NOT resolve user 1, must return 404
        mockMvc.perform(get("/api/v1/auth/me")
                        .with(jwt().jwt(j -> j.subject("unknown-user-sub")))
                        .header("X-User-Id", 1L))
                .andExpect(status().isNotFound());
    }
}
