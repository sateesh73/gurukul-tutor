package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionPackage;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * MongoDB document representing a company's configurable package plan (price & duration).
 * Package-protected within the subscription feature package.
 */
@Document(collection = "package_plans")
@CompoundIndex(name = "idx_company_package_plan", def = "{'companyId': 1, 'subscriptionPackage': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class PackagePlan {

    @Id
    private String planId;

    private Long companyId;

    private SubscriptionPackage subscriptionPackage;

    private BigDecimal price;

    private int durationDays;

    @Builder.Default
    private boolean active = true;

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();
}
