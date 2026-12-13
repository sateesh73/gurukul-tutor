package com.gurukul.authservice.web;

import com.gurukul.authservice.onboarding.CreateOnboardingRequest;
import com.gurukul.authservice.onboarding.OnboardingRequestDto;
import com.gurukul.authservice.onboarding.OnboardingRequestService;
import com.gurukul.authservice.security.TenantSecurityService;
import com.gurukul.authservice.security.UserContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/onboarding-requests")
@RequiredArgsConstructor
public class OnboardingController {

    private final OnboardingRequestService onboardingService;
    private final TenantSecurityService tenantSecurityService;

    @PostMapping
    public ResponseEntity<OnboardingRequestDto> submit(@Valid @RequestBody CreateOnboardingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(onboardingService.submit(request));
    }

    @GetMapping
    public ResponseEntity<List<OnboardingRequestDto>> listAll() {
        requireGurukulAdmin();
        return ResponseEntity.ok(onboardingService.listAll());
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<OnboardingRequestDto> approve(@PathVariable Long id) {
        requireGurukulAdmin();
        String actor = UserContext.getCurrentUsername() != null ? UserContext.getCurrentUsername() : "gurukul-admin";
        return ResponseEntity.ok(onboardingService.approve(id, actor));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<OnboardingRequestDto> reject(@PathVariable Long id) {
        requireGurukulAdmin();
        String actor = UserContext.getCurrentUsername() != null ? UserContext.getCurrentUsername() : "gurukul-admin";
        return ResponseEntity.ok(onboardingService.reject(id, actor));
    }

    private void requireGurukulAdmin() {
        if (!tenantSecurityService.isGurukulAdmin()) {
            throw new AccessDeniedException("Only Gurukul Platform Admin can manage onboarding requests");
        }
    }
}
