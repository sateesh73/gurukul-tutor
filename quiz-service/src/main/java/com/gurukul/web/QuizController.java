package com.gurukul.web;

import com.gurukul.dto.QuizDto;
import com.gurukul.dto.QuizStatus;
import com.gurukul.dto.QuizSummaryDto;
import com.gurukul.dto.UpsertQuizRequest;
import com.gurukul.quiz.QuizService;
import com.gurukul.security.QuizSecurityService;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * REST controller for multi-tenant MCQ Quiz CRUD.
 * Strictly restricts quiz creation, modification, status updates, and deletion to TEACHER role.
 */
@RestController
@RequestMapping("/api/v1/quizzes")
@RequiredArgsConstructor
@Validated
public class QuizController {

    private final QuizService quizService;
    private final QuizSecurityService quizSecurity;

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> currentContext(Authentication authentication) {
        return ResponseEntity.ok(Map.of(
                "userId", String.valueOf(UserContext.extractUserId(authentication)),
                "companyId", UserContext.requireCompanyId(authentication),
                "teacher", quizSecurity.isTeacher(authentication),
                "staff", UserContext.hasStaffRole(authentication)
        ));
    }

    @PostMapping
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public ResponseEntity<QuizDto> create(
            Authentication authentication,
            @Valid @RequestBody UpsertQuizRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        String username = UserContext.extractUsername(authentication);
        QuizDto created = quizService.create(companyId, userId, username, request);
        return ResponseEntity.created(URI.create("/api/v1/quizzes/" + created.quizId()))
                .body(created);
    }

    @GetMapping
    public ResponseEntity<List<QuizSummaryDto>> findAll(
            Authentication authentication,
            @RequestParam(required = false) String courseId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isTeacher = quizSecurity.isTeacher(authentication);
        return ResponseEntity.ok(quizService.findAll(companyId, courseId, isTeacher));
    }

    @GetMapping("/page")
    public ResponseEntity<Page<QuizSummaryDto>> findAllPaged(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isTeacher = quizSecurity.isTeacher(authentication);
        return ResponseEntity.ok(quizService.findAllPaged(companyId, isTeacher, pageable));
    }

    @GetMapping("/{quizId}")
    public ResponseEntity<QuizDto> findById(
            Authentication authentication,
            @PathVariable String quizId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isTeacher = quizSecurity.isTeacher(authentication);
        return ResponseEntity.ok(quizService.findById(companyId, quizId, isTeacher));
    }

    @PutMapping("/{quizId}")
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public ResponseEntity<QuizDto> update(
            Authentication authentication,
            @PathVariable String quizId,
            @Valid @RequestBody UpsertQuizRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        return ResponseEntity.ok(quizService.update(companyId, quizId, userId, request));
    }

    @PatchMapping("/{quizId}/status")
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public ResponseEntity<QuizDto> updateStatus(
            Authentication authentication,
            @PathVariable String quizId,
            @RequestParam QuizStatus status) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        return ResponseEntity.ok(quizService.updateStatus(companyId, quizId, userId, status));
    }

    @DeleteMapping("/{quizId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@quizSecurity.isTeacher(authentication)")
    public void delete(
            Authentication authentication,
            @PathVariable String quizId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        quizService.delete(companyId, quizId, userId);
    }
}
