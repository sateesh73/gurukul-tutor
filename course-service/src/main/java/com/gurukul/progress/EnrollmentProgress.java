package com.gurukul.progress;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * PostgreSQL entity tracking student lesson progress, passed course quizzes, and certificate issuance per course.
 * Decoupled from Subscription so learning history persists across subscription renewals.
 * Package-protected within the progress feature package.
 */
@Entity
@Table(
        name = "enrollment_progress",
        uniqueConstraints = @UniqueConstraint(name = "idx_user_company_course_progress", columnNames = {"userId", "companyId", "courseId"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class EnrollmentProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String progressId;

    private String userId;

    private Long companyId;

    private String courseId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private Set<String> completedLessonIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private Set<String> passedQuizIds = new LinkedHashSet<>();

    private int totalLessons;

    private double progressPercent;

    private boolean completed;

    private String certificateId;

    private LocalDateTime lastAccessedAt;

    private LocalDateTime completedAt;
}
