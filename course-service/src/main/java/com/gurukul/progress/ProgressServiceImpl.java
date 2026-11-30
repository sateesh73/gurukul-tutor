package com.gurukul.progress;

import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.EnrollmentProgressDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Service implementation for student course progress, passed quizzes, and certificate generation.
 * Package-protected within the progress feature package.
 */
@Service
@RequiredArgsConstructor
class ProgressServiceImpl implements ProgressService {

    private final EnrollmentProgressRepository progressRepository;
    private final CourseService courseService;

    @Override
    public EnrollmentProgressDto completeLesson(String userId, Long companyId, String courseId, String lessonId) {
        CourseDto course = courseService.findById(companyId, courseId, false);
        Set<String> allLessonIds = extractLessonIds(course);
        if (!allLessonIds.contains(lessonId)) {
            throw new ResourceNotFoundException("Lesson not found in course: " + lessonId);
        }

        LocalDateTime now = LocalDateTime.now();
        EnrollmentProgress progress = progressRepository.findByUserIdAndCompanyIdAndCourseId(userId, companyId, courseId)
                .orElseGet(() -> EnrollmentProgress.builder()
                        .userId(userId)
                        .companyId(companyId)
                        .courseId(courseId)
                        .completedLessonIds(new LinkedHashSet<>())
                        .passedQuizIds(new LinkedHashSet<>())
                        .build());

        if (progress.getCompletedLessonIds() == null) {
            progress.setCompletedLessonIds(new LinkedHashSet<>());
        }
        progress.getCompletedLessonIds().add(lessonId);
        progress.setTotalLessons(allLessonIds.size());
        progress.setLastAccessedAt(now);

        double percent = allLessonIds.isEmpty()
                ? 0.0
                : Math.round((progress.getCompletedLessonIds().size() * 10000.0) / allLessonIds.size()) / 100.0;
        progress.setProgressPercent(Math.min(100.0, percent));

        if (!allLessonIds.isEmpty() && progress.getCompletedLessonIds().containsAll(allLessonIds)) {
            progress.setCompleted(true);
            if (progress.getCompletedAt() == null) {
                progress.setCompletedAt(now);
            }
            if (progress.getCertificateId() == null) {
                progress.setCertificateId("CERT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            }
        }

        return toDto(progressRepository.save(progress));
    }

    @Override
    public EnrollmentProgressDto recordQuizPassed(String userId, Long companyId, String courseId, String quizId) {
        if (!StringUtils.hasText(userId) || companyId == null || !StringUtils.hasText(courseId) || !StringUtils.hasText(quizId)) {
            throw new IllegalArgumentException("userId, companyId, courseId, and quizId are required to record passed quiz.");
        }
        CourseDto course = courseService.findById(companyId, courseId, true);
        int totalLessons = extractLessonIds(course).size();
        LocalDateTime now = LocalDateTime.now();

        EnrollmentProgress progress = progressRepository.findByUserIdAndCompanyIdAndCourseId(userId, companyId, courseId)
                .orElseGet(() -> EnrollmentProgress.builder()
                        .userId(userId)
                        .companyId(companyId)
                        .courseId(courseId)
                        .completedLessonIds(new LinkedHashSet<>())
                        .passedQuizIds(new LinkedHashSet<>())
                        .totalLessons(totalLessons)
                        .build());

        if (progress.getPassedQuizIds() == null) {
            progress.setPassedQuizIds(new LinkedHashSet<>());
        }
        progress.getPassedQuizIds().add(quizId);
        if (progress.getTotalLessons() <= 0) {
            progress.setTotalLessons(totalLessons);
        }
        progress.setLastAccessedAt(now);
        return toDto(progressRepository.save(progress));
    }

    @Override
    public EnrollmentProgressDto getProgress(String userId, Long companyId, String courseId) {
        CourseDto course = courseService.findById(companyId, courseId, false);
        int totalLessons = extractLessonIds(course).size();
        return progressRepository.findByUserIdAndCompanyIdAndCourseId(userId, companyId, courseId)
                .map(this::toDto)
                .orElseGet(() -> new EnrollmentProgressDto(
                        null, userId, companyId, courseId,
                        Collections.emptySet(), Collections.emptySet(),
                        totalLessons, 0.0, false, null, null, null
                ));
    }

    @Override
    public List<EnrollmentProgressDto> getMyProgress(String userId, Long companyId) {
        return progressRepository.findByUserIdAndCompanyId(userId, companyId).stream()
                .map(this::toDto)
                .toList();
    }

    private Set<String> extractLessonIds(CourseDto course) {
        Set<String> ids = new LinkedHashSet<>();
        if (course.modules() != null) {
            for (CourseModuleDto module : course.modules()) {
                if (module.lessons() != null) {
                    for (LessonDto lesson : module.lessons()) {
                        ids.add(lesson.lessonId());
                    }
                }
            }
        }
        return ids;
    }

    private EnrollmentProgressDto toDto(EnrollmentProgress progress) {
        Set<String> completedIds = progress.getCompletedLessonIds() != null
                ? Collections.unmodifiableSet(new LinkedHashSet<>(progress.getCompletedLessonIds()))
                : Collections.emptySet();
        Set<String> passedQuizzes = progress.getPassedQuizIds() != null
                ? Collections.unmodifiableSet(new LinkedHashSet<>(progress.getPassedQuizIds()))
                : Collections.emptySet();
        return new EnrollmentProgressDto(
                progress.getProgressId(),
                progress.getUserId(),
                progress.getCompanyId(),
                progress.getCourseId(),
                completedIds,
                passedQuizzes,
                progress.getTotalLessons(),
                progress.getProgressPercent(),
                progress.isCompleted(),
                progress.getCertificateId(),
                progress.getLastAccessedAt(),
                progress.getCompletedAt()
        );
    }
}
