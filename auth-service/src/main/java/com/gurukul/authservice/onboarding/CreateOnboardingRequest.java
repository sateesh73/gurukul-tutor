package com.gurukul.authservice.onboarding;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOnboardingRequest(
        @NotBlank(message = "Institution name is required")
        @Size(max = 150)
        String institutionName,

        @NotBlank(message = "Contact email is required")
        @Email(message = "Valid email is required")
        @Size(max = 255)
        String contactEmail
) {}
