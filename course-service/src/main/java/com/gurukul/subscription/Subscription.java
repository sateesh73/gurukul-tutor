package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * MongoDB document representing a user's package subscription and individual course purchases.
 * Package-protected within the subscription feature package.
 */
@Document(collection = "subscriptions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Subscription {

    @Id
    private String subscriptionId;

    @Indexed(unique = true)
    private String userId;

    @Builder.Default
    private SubscriptionPackage activePackage = SubscriptionPackage.NONE;

    @Builder.Default
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    private LocalDateTime packageStartDate;

    private LocalDateTime packageEndDate;

    @Builder.Default
    private Set<String> purchasedCourseIds = new LinkedHashSet<>();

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
