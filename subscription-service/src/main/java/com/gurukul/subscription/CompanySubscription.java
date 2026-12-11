package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * B2B subscription: represents a company enrolling in a platform product (e.g. COURSE, NOTES).
 * Package-protected within the subscription feature package.
 */
@Entity
@Table(
        name = "company_subscriptions",
        uniqueConstraints = @UniqueConstraint(name = "idx_company_product_sub", columnNames = {"companyId", "productCode"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class CompanySubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String subscriptionId;

    private Long companyId;

    private String productCode;

    @Enumerated(EnumType.STRING)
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
