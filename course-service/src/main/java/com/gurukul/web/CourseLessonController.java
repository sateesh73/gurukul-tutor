package com.gurukul.web;

import com.gurukul.course.CourseService;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.UpsertLessonRequest;
import com.gurukul.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;

/**
 * REST controller for Course Lesson CRUD operations and video/text uploads.
 */
@RestController
@RequestMapping("/api/v1/courses/{courseId}/modules/{moduleId}/lessons")
@RequiredArgsConstructor
@Validated
public class CourseLessonController {

    private final CourseService courseService;

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<LessonDto> addLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @Valid @RequestBody UpsertLessonRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        LessonDto created = courseService.addLesson(companyId, userId, canManageAll, courseId, moduleId, request);
        return ResponseEntity.created(URI.create(
                        "/api/v1/courses/" + courseId + "/modules/" + moduleId + "/lessons/" + created.lessonId()))
                .body(created);
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<LessonDto> uploadVideoLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @RequestPart("file") MultipartFile file,
            @RequestParam("title") String title,
            @RequestParam(value = "durationMinutes", defaultValue = "0") int durationMinutes,
            @RequestParam(value = "preview", defaultValue = "false") boolean preview,
            @RequestParam(value = "textContent", required = false) String textContent) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        LessonDto created = courseService.uploadVideoLesson(
                companyId, userId, canManageAll, courseId, moduleId,
                title, durationMinutes, preview, textContent, file);
        return ResponseEntity.created(URI.create(
                        "/api/v1/courses/" + courseId + "/modules/" + moduleId + "/lessons/" + created.lessonId()))
                .body(created);
    }

    @PostMapping(value = "/{lessonId}/video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<LessonDto> replaceLessonVideo(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId,
            @RequestPart("file") MultipartFile file) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        return ResponseEntity.ok(courseService.replaceLessonVideo(
                companyId, userId, canManageAll, courseId, moduleId, lessonId, file));
    }

    @GetMapping
    public ResponseEntity<List<LessonDto>> getLessons(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);
        return ResponseEntity.ok(courseService.getLessons(companyId, courseId, moduleId, isStaff));
    }

    @GetMapping("/{lessonId}")
    public ResponseEntity<LessonDto> getLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        boolean isStaff = UserContext.hasStaffRole(authentication);
        return ResponseEntity.ok(courseService.getLesson(companyId, courseId, moduleId, lessonId, isStaff));
    }

    @PutMapping("/{lessonId}")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<LessonDto> updateLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId,
            @Valid @RequestBody UpsertLessonRequest request) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        return ResponseEntity.ok(courseService.updateLesson(
                companyId, userId, canManageAll, courseId, moduleId, lessonId, request));
    }

    @DeleteMapping("/{lessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('TEACHER')")
    public void deleteLesson(
            Authentication authentication,
            @PathVariable String courseId,
            @PathVariable String moduleId,
            @PathVariable String lessonId) {
        Long companyId = UserContext.requireCompanyId(authentication);
        String userId = UserContext.extractUserId(authentication);
        boolean canManageAll = UserContext.isAdminOrAssociate(authentication);
        courseService.deleteLesson(companyId, userId, canManageAll, courseId, moduleId, lessonId);
    }
}
