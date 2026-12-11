package com.gurukul.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public record CourseDto(
        String courseId,
        Long companyId,
        String name,
        String description,
        BigDecimal price,
        SubscriptionPackage subscriptionPackage,
        CourseStatus status,
        String category,
        String targetGroup,
        List<String> tags,
        Set<String> batchIds,
        Set<String> instructorIds,
        List<CourseModuleDto> modules,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
}
