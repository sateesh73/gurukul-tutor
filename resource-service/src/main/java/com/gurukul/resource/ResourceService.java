package com.gurukul.resource;

import com.gurukul.client.SubscriptionClient;
import com.gurukul.dto.CreateResourceToolRequest;
import com.gurukul.dto.ResourceToolDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import com.gurukul.dto.UpdateResourceToolRequest;
import com.gurukul.events.ResourceEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ResourceService {

    private final ResourceToolRepository repository;
    private final ResourceEventPublisher eventPublisher;
    private final SubscriptionClient subscriptionClient;

    public ResourceToolDto create(Long companyId, String username, CreateResourceToolRequest req) {
        String resolvedProductCode = StringUtils.hasText(req.productCode())
                ? req.productCode().trim().toUpperCase()
                : req.toolType().name();
        SubscriptionPackage pkg = req.subscriptionPackage() != null
                ? req.subscriptionPackage()
                : SubscriptionPackage.NONE;

        ResourceTool entity = ResourceTool.builder()
                .companyId(companyId)
                .title(req.title().trim())
                .description(req.description())
                .toolType(req.toolType())
                .productCode(resolvedProductCode)
                .subscriptionPackage(pkg)
                .targetAudience(req.targetAudience() != null ? req.targetAudience() : "ALL")
                .price(req.price() != null ? req.price() : BigDecimal.ZERO)
                .sellable(req.sellable() == null || req.sellable())
                .payload(req.payload() != null ? req.payload() : new HashMap<>())
                .createdBy(username)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        ResourceToolDto saved = toDto(repository.save(entity));
        eventPublisher.publishResourceUpserted(saved);
        return saved;
    }

    public ResourceToolDto update(Long companyId, String resourceId, UpdateResourceToolRequest req) {
        ResourceTool existing = repository.findByResourceIdAndCompanyId(resourceId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource tool not found"));

        String resolvedProductCode = StringUtils.hasText(req.productCode())
                ? req.productCode().trim().toUpperCase()
                : req.toolType().name();
        SubscriptionPackage pkg = req.subscriptionPackage() != null
                ? req.subscriptionPackage()
                : existing.getSubscriptionPackage();

        existing.setTitle(req.title().trim());
        existing.setDescription(req.description());
        existing.setToolType(req.toolType());
        existing.setProductCode(resolvedProductCode);
        existing.setSubscriptionPackage(pkg);
        if (req.targetAudience() != null) {
            existing.setTargetAudience(req.targetAudience());
        }
        if (req.price() != null) {
            existing.setPrice(req.price());
        }
        if (req.sellable() != null) {
            existing.setSellable(req.sellable());
        }
        if (req.payload() != null) {
            existing.setPayload(req.payload());
        }
        existing.setUpdatedAt(Instant.now());

        ResourceToolDto saved = toDto(repository.save(existing));
        eventPublisher.publishResourceUpserted(saved);
        return saved;
    }

    public List<ResourceToolDto> list(Long companyId, ToolType toolType, SubscriptionPackage subscriptionPackage) {
        List<ResourceTool> rows;
        if (toolType != null) {
            rows = repository.findByCompanyIdAndToolTypeOrderByCreatedAtDesc(companyId, toolType);
        } else if (subscriptionPackage != null) {
            rows = repository.findByCompanyIdAndSubscriptionPackageOrderByCreatedAtDesc(companyId, subscriptionPackage);
        } else {
            rows = repository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        }
        return rows.stream().map(this::toDto).toList();
    }

    public ResourceToolDto getById(Long companyId, String resourceId, boolean isStaff) {
        ResourceTool tool = repository.findByResourceIdAndCompanyId(resourceId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource tool not found"));
        if (!isStaff && tool.isSellable() && tool.getSubscriptionPackage() != SubscriptionPackage.NONE) {
            subscriptionClient.requireStudentResourceAccess(
                    tool.getProductCode(),
                    tool.getResourceId(),
                    tool.getSubscriptionPackage()
            );
        }
        return toDto(tool);
    }

    public void delete(Long companyId, String resourceId) {
        ResourceTool tool = repository.findByResourceIdAndCompanyId(resourceId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Resource tool not found"));
        repository.delete(tool);
        eventPublisher.publishResourceDeleted(resourceId, companyId, tool.getProductCode());
    }

    private ResourceToolDto toDto(ResourceTool r) {
        return new ResourceToolDto(
                r.getResourceId(),
                r.getCompanyId(),
                r.getTitle(),
                r.getDescription(),
                r.getToolType(),
                r.getProductCode(),
                r.getSubscriptionPackage(),
                r.getTargetAudience(),
                r.getPrice(),
                r.isSellable(),
                r.getPayload(),
                r.getCreatedBy(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
