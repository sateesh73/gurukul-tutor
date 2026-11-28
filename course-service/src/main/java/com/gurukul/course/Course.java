package com.gurukul.course;

import com.gurukul.dto.SubscriptionPackage;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * MongoDB document representing a course.
 * Package-protected within the course feature package.
 */
@Document(collection = "courses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Course {

    @Id
    private String courseId;

    @Indexed(unique = true)
    private String name;

    private String description;

    private BigDecimal price;

    @Builder.Default
    private SubscriptionPackage subscriptionPackage = SubscriptionPackage.NONE;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();
}
