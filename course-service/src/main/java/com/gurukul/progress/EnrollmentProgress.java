package com.gurukul.progress;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * MongoDB document tracking student lesson progress, passed course quizzes, and certificate issuance per course.
 * Decoupled from Subscription so learning history persists across subscription renewals.
 * Package-protected within the progress feature package.
 */
@Document(collection = "enrollment_progress")
@CompoundIndex(name = "idx_user_company_course_progress", def = "{'userId': 1, 'companyId': 1, 'courseId': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class EnrollmentProgress {

    @Id
    private String progressId;

    private String userId;

    private Long companyId;

    private String courseId;

    @Builder.Default
    private Set<String> completedLessonIds = new LinkedHashSet<>();

    @Builder.Default
    private Set<String> passedQuizIds = new LinkedHashSet<>();

    private int totalLessons;

    private double progressPercent;

    private boolean completed;

    private String certificateId;

    private LocalDateTime lastAccessedAt;

    private LocalDateTime completedAt;
}
