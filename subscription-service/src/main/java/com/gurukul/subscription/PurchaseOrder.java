package com.gurukul.subscription;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Document(collection = "purchase_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class PurchaseOrder {

    @Id
    private String orderId;

    @Indexed
    private String userId;

    @Indexed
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
