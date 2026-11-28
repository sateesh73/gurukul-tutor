package com.gurukul.product;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * MongoDB document representing a platform product (e.g. COURSE, NOTES, ONLINE_VIDEO).
 * Managed exclusively by Gurukul Admin.
 * Package-protected within the product feature package.
 */
@Document(collection = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Product {

    @Id
    private String productId;

    @Indexed(unique = true)
    private String productCode;

    private String name;

    private String description;

    private BigDecimal monthlyPrice;

    @Builder.Default
    private boolean active = true;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Builder.Default
    private LocalDateTime updatedAt = LocalDateTime.now();
}
