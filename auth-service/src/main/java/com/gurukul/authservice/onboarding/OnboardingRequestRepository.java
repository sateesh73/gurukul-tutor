package com.gurukul.authservice.onboarding;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface OnboardingRequestRepository extends JpaRepository<OnboardingRequest, Long> {
    List<OnboardingRequest> findAllByOrderByCreatedAtDesc();
}
