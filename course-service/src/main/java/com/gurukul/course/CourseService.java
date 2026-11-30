package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.UpsertLessonRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface CourseService {
    CourseDto create(Long companyId, CreateCourseRequest request);
    CourseDto create(Long companyId, String creatorUserId, CreateCourseRequest request);
    List<CourseDto> findAllByCompany(Long companyId);
    List<CourseDto> findPublishedByCompany(Long companyId);
    Page<CourseDto> findAllByCompany(Long companyId, Pageable pageable);
    Page<CourseDto> findPublishedByCompany(Long companyId, Pageable pageable);
    CourseDto findById(Long companyId, String courseId);
    CourseDto findById(Long companyId, String courseId, boolean includeUnpublished);
    List<CourseDto> findByCompanyAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage, boolean includeUnpublished);
    List<CourseDto> findByCompanyAndBatchId(Long companyId, String batchId, boolean includeUnpublished);
    CourseDto update(Long companyId, String courseId, CreateCourseRequest request);
    CourseDto update(Long companyId, String courseId, String callerUserId, boolean canManageAll, CreateCourseRequest request);
    CourseDto updateStatus(Long companyId, String courseId, CourseStatus status);
    CourseDto updateStatus(Long companyId, String courseId, String callerUserId, boolean canManageAll, CourseStatus status);
    void delete(Long companyId, String courseId);
    void delete(Long companyId, String courseId, String callerUserId, boolean canManageAll);
    int archiveAllByCompany(Long companyId);

    // Lesson CRUD & media upload
    LessonDto addLesson(Long companyId, String callerUserId, boolean canManageAll,
                        String courseId, String moduleId, UpsertLessonRequest request);
    LessonDto uploadVideoLesson(Long companyId, String callerUserId, boolean canManageAll,
                                String courseId, String moduleId, String title,
                                int durationMinutes, boolean preview, String textContent, MultipartFile file);
    LessonDto replaceLessonVideo(Long companyId, String callerUserId, boolean canManageAll,
                                 String courseId, String moduleId, String lessonId, MultipartFile file);
    List<LessonDto> getLessons(Long companyId, String courseId, String moduleId, boolean includeUnpublished);
    LessonDto getLesson(Long companyId, String courseId, String moduleId, String lessonId, boolean includeUnpublished);
    LessonDto updateLesson(Long companyId, String callerUserId, boolean canManageAll,
                           String courseId, String moduleId, String lessonId, UpsertLessonRequest request);
    void deleteLesson(Long companyId, String callerUserId, boolean canManageAll,
                      String courseId, String moduleId, String lessonId);
}
