package com.gurukul.course;

import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * PostgreSQL entity representing a company-scoped course with JSONB curriculum modules and lifecycle status.
 * Package-protected within the course feature package.
 */
@Entity
@Table(
        name = "courses",
        uniqueConstraints = {
                @UniqueConstraint(name = "idx_company_course_name", columnNames = {"companyId", "name"})
        },
        indexes = {
                @Index(name = "idx_company_course_status", columnList = "companyId, status"),
                @Index(name = "idx_company_status_pkg", columnList = "companyId, status, subscriptionPackage")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String courseId;

    private Long companyId;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private SubscriptionPackage subscriptionPackage = SubscriptionPackage.NONE;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private CourseStatus status = CourseStatus.DRAFT;

    private String category;

    private String targetGroup;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "course_batch_ids", joinColumns = @JoinColumn(name = "course_id"))
    @Column(name = "batch_id")
    @Builder.Default
    private Set<String> batchIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private Set<String> instructorIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<CourseModule> modules = new ArrayList<>();

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    static class CourseModule {
        private String moduleId;
        private String title;
        private int orderIndex;
        @Builder.Default
        private List<Lesson> lessons = new ArrayList<>();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    static class Lesson {
        private String lessonId;
        private String title;
        private LessonType type;
        private int durationMinutes;
        private boolean preview;
        private String textContent;
        private String videoUrl;
        private String contentType;
        private Long fileSizeBytes;
    }
}
