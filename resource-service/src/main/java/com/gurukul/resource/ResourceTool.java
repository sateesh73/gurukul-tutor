package com.gurukul.resource;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Document(collection = "resource_tools")
@CompoundIndex(name = "idx_company_tool_type", def = "{'companyId': 1, 'toolType': 1}")
@CompoundIndex(name = "idx_company_pkg", def = "{'companyId': 1, 'subscriptionPackage': 1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
class ResourceTool {

    @Id
    private String resourceId;

    @Indexed
    private Long companyId;

    private String title;

    private String description;

    private ToolType toolType;

    @Builder.Default
    private String productCode = "RESOURCES";

    @Builder.Default
    private SubscriptionPackage subscriptionPackage = SubscriptionPackage.NONE;

    private String targetAudience;

    @Builder.Default
    private BigDecimal price = BigDecimal.ZERO;

    @Builder.Default
    private boolean sellable = true;

    @Builder.Default
    private Map<String, Object> payload = new HashMap<>();

    private String createdBy;

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();
}
