package com.gurukul.product;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * PostgreSQL entity representing a platform product (e.g. COURSE, NOTES, ONLINE_VIDEO).
 * Managed exclusively by Gurukul Admin.
 * Package-protected within the product feature package.
 */
@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String productId;

    @Column(unique = true, nullable = false)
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
