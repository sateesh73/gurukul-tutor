package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * B2C subscription: represents a student's package tier and/or individual item purchases
 * under a company's acquired product.
 * Package-protected within the subscription feature package.
 */
@Entity
@Table(
        name = "student_subscriptions",
        uniqueConstraints = @UniqueConstraint(name = "idx_student_company_product_sub", columnNames = {"userId", "companyId", "productCode"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class StudentSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String subscriptionId;

    private String userId;

    private Long companyId;

    private String productCode;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private SubscriptionPackage activePackage = SubscriptionPackage.NONE;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    private LocalDateTime packageStartDate;

    private LocalDateTime packageEndDate;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "student_subscription_items", joinColumns = @JoinColumn(name = "subscription_id"))
    @Column(name = "item_id")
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
