package com.gurukul.web;

import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

/**
 * REST controller for Course CRUD operations.
 * Access level 1 (ADMIN), 2 (ASSOCIATE), and 3 (TEACHER) can create, update, or delete courses.
 * Any authenticated user can read courses.
 */
@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
@Validated
public class CourseController {

    private final CourseService courseService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ASSOCIATE', 'TEACHER')")
    public ResponseEntity<CourseDto> create(@Valid @RequestBody CreateCourseRequest request) {
        CourseDto created = courseService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/courses/" + created.courseId()))
                .body(created);
    }

    @GetMapping
    public ResponseEntity<List<CourseDto>> findAll(
            @RequestParam(required = false) SubscriptionPackage subscriptionPackage) {
        if (subscriptionPackage != null) {
            return ResponseEntity.ok(courseService.findBySubscriptionPackage(subscriptionPackage));
        }
        return ResponseEntity.ok(courseService.findAll());
    }

    @GetMapping("/page")
    public ResponseEntity<Page<CourseDto>> findAllPaged(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(courseService.findAll(pageable));
    }

    @GetMapping("/{courseId}")
    public ResponseEntity<CourseDto> findById(@PathVariable String courseId) {
        return ResponseEntity.ok(courseService.findById(courseId));
    }

    @PutMapping("/{courseId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ASSOCIATE', 'TEACHER')")
    public ResponseEntity<CourseDto> update(
            @PathVariable String courseId,
            @Valid @RequestBody CreateCourseRequest request) {
        return ResponseEntity.ok(courseService.update(courseId, request));
    }

    @DeleteMapping("/{courseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'ASSOCIATE', 'TEACHER')")
    public void delete(@PathVariable String courseId) {
        courseService.delete(courseId);
    }
}
