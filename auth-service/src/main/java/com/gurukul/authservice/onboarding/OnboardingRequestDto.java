package com.gurukul.authservice.onboarding;

import java.time.Instant;

public record OnboardingRequestDto(
        Long id,
        String institutionName,
        String contactEmail,
        OnboardingStatus status,
        Long provisionedCompanyId,
        String provisionedCompanyCode,
        String reviewedBy,
        Instant reviewedAt,
        Instant createdAt
) {}
