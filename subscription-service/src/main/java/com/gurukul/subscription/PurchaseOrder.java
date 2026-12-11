package com.gurukul.subscription;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "purchase_orders",
        indexes = {
                @Index(name = "idx_po_user_id", columnList = "userId"),
                @Index(name = "idx_po_company_id", columnList = "companyId")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String orderId;

    private String userId;

    private Long companyId;

    private String subscriptionType;

    private String productCode;

    private String referenceId;

    private BigDecimal amount;

    @Builder.Default
    private String status = "COMPLETED";

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}
