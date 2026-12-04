package com.gurukul.web;

import com.gurukul.dto.CreateResourceToolRequest;
import com.gurukul.dto.ResourceToolDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import com.gurukul.dto.UpdateResourceToolRequest;
import com.gurukul.resource.ResourceService;
import com.gurukul.security.RequestContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/resources")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceService resourceService;

    @GetMapping
    public List<ResourceToolDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestParam(required = false) ToolType toolType,
            @RequestParam(required = false) SubscriptionPackage subscriptionPackage) {
        return resourceService.list(RequestContext.resolveCompanyId(jwt, companyContext), toolType, subscriptionPackage);
    }

    @GetMapping("/{resourceId}")
    public ResourceToolDto getById(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @PathVariable String resourceId) {
        return resourceService.getById(
                RequestContext.resolveCompanyId(jwt, companyContext),
                resourceId,
                RequestContext.isStaff(authentication, accessContext));
    }

    @PostMapping
    public ResponseEntity<ResourceToolDto> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateResourceToolRequest request) {
        ResourceToolDto created = resourceService.create(
                RequestContext.resolveCompanyId(jwt, companyContext),
                RequestContext.resolveUsername(jwt),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{resourceId}")
    public ResourceToolDto update(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String resourceId,
            @Valid @RequestBody UpdateResourceToolRequest request) {
        return resourceService.update(RequestContext.resolveCompanyId(jwt, companyContext), resourceId, request);
    }

    @DeleteMapping("/{resourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String resourceId) {
        resourceService.delete(RequestContext.resolveCompanyId(jwt, companyContext), resourceId);
    }
}
