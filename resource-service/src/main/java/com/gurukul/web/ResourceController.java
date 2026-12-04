package com.gurukul.web;

import com.gurukul.dto.CreateResourceToolRequest;
import com.gurukul.dto.ResourceToolDto;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import com.gurukul.dto.UpdateResourceToolRequest;
import com.gurukul.resource.ResourceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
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
        return resourceService.list(resolveCompanyId(jwt, companyContext), toolType, subscriptionPackage);
    }

    @GetMapping("/{resourceId}")
    public ResourceToolDto getById(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @RequestHeader(value = "X-Access-Context", required = false) String accessContext,
            @PathVariable String resourceId) {
        boolean isStaff = isStaff(authentication, accessContext);
        return resourceService.getById(resolveCompanyId(jwt, companyContext), resourceId, isStaff);
    }

    @PostMapping
    public ResponseEntity<ResourceToolDto> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @Valid @RequestBody CreateResourceToolRequest request) {
        String username = jwt != null ? jwt.getClaimAsString("preferred_username") : "system";
        ResourceToolDto created = resourceService.create(resolveCompanyId(jwt, companyContext), username, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{resourceId}")
    public ResourceToolDto update(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String resourceId,
            @Valid @RequestBody UpdateResourceToolRequest request) {
        return resourceService.update(resolveCompanyId(jwt, companyContext), resourceId, request);
    }

    @DeleteMapping("/{resourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "X-Company-Context", required = false) String companyContext,
            @PathVariable String resourceId) {
        resourceService.delete(resolveCompanyId(jwt, companyContext), resourceId);
    }

    private Long resolveCompanyId(Jwt jwt, String companyContext) {
        if (StringUtils.hasText(companyContext)) {
            return Long.parseLong(companyContext.trim());
        }
        if (jwt != null) {
            Object claim = jwt.getClaim("company_id");
            if (claim instanceof Number n) return n.longValue();
            if (claim instanceof String s && StringUtils.hasText(s)) return Long.parseLong(s.trim());
        }
        return 1L;
    }

    private boolean isStaff(Authentication auth, String accessContext) {
        if (StringUtils.hasText(accessContext)) {
            String upper = accessContext.trim().toUpperCase();
            return "ADMIN".equals(upper) || "ASSOCIATE".equals(upper) || "TEACHER".equals(upper);
        }
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", "").toUpperCase())
                .anyMatch(r -> r.equals("GURUKUL_ADMIN") || r.equals("ADMIN") || r.equals("ASSOCIATE") || r.equals("TEACHER"));
    }
}
