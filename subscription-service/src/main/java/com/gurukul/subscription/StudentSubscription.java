package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * B2C subscription: represents a student's package tier and/or individual item purchases
 * under a company's acquired product.
 * Package-protected within the subscription feature package.
 */
@Document(collection = "student_subscriptions")
@CompoundIndex(name = "idx_student_company_product_sub", def = "{'userId': 1, 'companyId': 1, 'productCode': 1}", unique = true)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class StudentSubscription {

    @Id
    private String subscriptionId;

    private String userId;

    private Long companyId;

    private String productCode;

    @Builder.Default
    private SubscriptionPackage activePackage = SubscriptionPackage.NONE;

    @Builder.Default
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    private LocalDateTime packageStartDate;

    private LocalDateTime packageEndDate;

    @Builder.Default
    private Set<String> purchasedItemIds = new LinkedHashSet<>();

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();

    boolean hasActivePackageAt(LocalDateTime now) {
        return activePackage != null
                && activePackage != SubscriptionPackage.NONE
                && status == SubscriptionStatus.ACTIVE
                && (packageEndDate == null || !now.isAfter(packageEndDate));
    }
}
