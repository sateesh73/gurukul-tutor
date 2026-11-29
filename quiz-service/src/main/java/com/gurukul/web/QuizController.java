package com.gurukul.web;

import com.gurukul.security.UserContext;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Starter REST controller for quiz-service verifying JWT + tenant context.
 */
@RestController
@RequestMapping("/api/v1/quizzes")
public class QuizController {

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> currentContext(Authentication authentication) {
        return ResponseEntity.ok(Map.of(
                "userId", String.valueOf(UserContext.extractUserId(authentication)),
                "companyId", UserContext.requireCompanyId(authentication),
                "staff", UserContext.hasStaffRole(authentication)
        ));
    }
}
