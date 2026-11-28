package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionStatus;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * B2B subscription: represents a company enrolling in a platform product (e.g. COURSE, NOTES).
 * Package-protected within the subscription feature package.
 */
@Document(collection = "company_subscriptions")
@CompoundIndex(name = "idx_company_product_sub", def = "{'companyId': 1, 'productCode': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class CompanySubscription {

    @Id
    private String subscriptionId;

    private Long companyId;

    private String productCode;

    @Builder.Default
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    private LocalDateTime startDate;

    private LocalDateTime endDate;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    boolean isActiveAt(LocalDateTime now) {
        return status == SubscriptionStatus.ACTIVE && (endDate == null || !now.isAfter(endDate));
    }
}
