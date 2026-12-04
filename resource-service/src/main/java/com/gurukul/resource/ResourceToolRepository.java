package com.gurukul.resource;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface ResourceToolRepository extends MongoRepository<ResourceTool, String> {
    List<ResourceTool> findByCompanyIdOrderByCreatedAtDesc(Long companyId);
    List<ResourceTool> findByCompanyIdAndToolTypeOrderByCreatedAtDesc(Long companyId, ToolType toolType);
    List<ResourceTool> findByCompanyIdAndSubscriptionPackageOrderByCreatedAtDesc(Long companyId, SubscriptionPackage pkg);
    Optional<ResourceTool> findByResourceIdAndCompanyId(String resourceId, Long companyId);
}
