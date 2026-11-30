package com.gurukul.course;

import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * MongoDB document representing a company-scoped course with curriculum modules and lifecycle status.
 * Package-protected within the course feature package.
 */
@Document(collection = "courses")
@CompoundIndexes({
    @CompoundIndex(name = "idx_company_course_name", def = "{'companyId': 1, 'name': 1}", unique = true),
    @CompoundIndex(name = "idx_company_course_status", def = "{'companyId': 1, 'status': 1}"),
    @CompoundIndex(name = "idx_company_status_pkg", def = "{'companyId': 1, 'status': 1, 'subscriptionPackage': 1}"),
    @CompoundIndex(name = "idx_company_course_batch", def = "{'companyId': 1, 'batchIds': 1}")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Course {

    @Id
    private String courseId;

    @Indexed
    private Long companyId;

    private String name;

    private String description;

    private BigDecimal price;

    @Builder.Default
    private SubscriptionPackage subscriptionPackage = SubscriptionPackage.NONE;

    @Builder.Default
    private CourseStatus status = CourseStatus.DRAFT;

    private String category;

    private String targetGroup;

    @Builder.Default
    private List<String> tags = new ArrayList<>();

    @Builder.Default
    private Set<String> batchIds = new LinkedHashSet<>();

    @Builder.Default
    private Set<String> instructorIds = new LinkedHashSet<>();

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
