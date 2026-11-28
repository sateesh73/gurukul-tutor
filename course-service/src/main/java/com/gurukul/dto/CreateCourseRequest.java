package com.gurukul.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

public record CreateCourseRequest(
        @NotBlank(message = "Course name is required")
        String name,

        String description,

        @NotNull(message = "Course price is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Course price must be non-negative")
        BigDecimal price,

        SubscriptionPackage subscriptionPackage,

        CourseStatus status,

        String category,

        String targetGroup,

        List<String> tags,

        Set<String> batchIds,

        Set<String> instructorIds,

        List<@Valid CourseModuleDto> modules
) {
    public CreateCourseRequest(String name, String description, BigDecimal price, SubscriptionPackage subscriptionPackage) {
        this(name, description, price, subscriptionPackage, CourseStatus.PUBLISHED, null, null, null, null, null, null);
    }

    public CreateCourseRequest(String name, String description, BigDecimal price, SubscriptionPackage subscriptionPackage,
                               CourseStatus status, String category, String targetGroup,
                               List<String> tags, List<CourseModuleDto> modules) {
        this(name, description, price, subscriptionPackage, status, category, targetGroup, tags, null, null, modules);
    }
}
