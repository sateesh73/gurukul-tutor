package com.gurukul.authservice.onboarding;

import com.gurukul.authservice.audit.AuditLogService;
import com.gurukul.authservice.company.CompanyService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import com.gurukul.authservice.events.AuthEventPublisher;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import com.gurukul.authservice.mail.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class OnboardingRequestService {

    private final OnboardingRequestRepository repository;
    private final CompanyService companyService;
    private final AuthEventPublisher eventPublisher;
    private final EmailService emailService;
    private final AuditLogService auditLogService;

    @Value("${app.mail.admin-email:sateesh@gurukul.com}")
    private String platformAdminEmail;

    @Value("${app.public-base-url:http://localhost:3000}")
    private String publicBaseUrl;

    public OnboardingRequestDto submit(CreateOnboardingRequest request) {
        String name = request.institutionName().trim();
        String email = request.contactEmail().trim().toLowerCase(Locale.ROOT);

        OnboardingRequest saved = repository.save(OnboardingRequest.builder()
                .institutionName(name)
                .contactEmail(email)
                .status(OnboardingStatus.PENDING)
                .build());

        eventPublisher.publishOnboardingRequested(saved.getId(), name, email);

        emailService.sendEmail(
                email,
                "Gurukul Tutor - Onboarding Request Received",
                "Hello,\n\nWe have received your institution onboarding request for \"" + name + "\".\n"
                        + "Our platform administrator will review your request and send your workspace credentials shortly.\n\n"
                        + "Regards,\nGurukul Tutor Team"
        );
        emailService.sendEmail(
                platformAdminEmail,
                "[Gurukul Admin] New Onboarding Request: " + name,
                "A new institution onboarding request was submitted:\n\n"
                        + "Institution: " + name + "\n"
                        + "Contact Email: " + email + "\n\n"
                        + "Review it in the Gurukul Admin Dashboard: " + publicBaseUrl + "/admin/dashboard"
        );
        auditLogService.record("ONBOARDING_REQUEST_SUBMITTED", null, email,
                "Submitted onboarding request #" + saved.getId() + " for " + name);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<OnboardingRequestDto> listAll() {
        return repository.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    public OnboardingRequestDto approve(Long requestId, String reviewerUsername) {
        OnboardingRequest req = repository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Onboarding request not found: " + requestId));
        if (req.getStatus() != OnboardingStatus.PENDING) {
            return toDto(req);
        }

        String code = generateUniqueCode(req.getInstitutionName());
        CompanyDto company = companyService.create(
                new CreateCompanyRequest(req.getInstitutionName(), code, req.getContactEmail(), null)
        );

        req.setStatus(OnboardingStatus.APPROVED);
        req.setProvisionedCompanyId(company.companyId());
        req.setProvisionedCompanyCode(company.code());
        req.setReviewedBy(reviewerUsername);
        req.setReviewedAt(Instant.now());
        OnboardingRequest saved = repository.save(req);

        emailService.sendEmail(
                req.getContactEmail(),
                "Gurukul Tutor - Workspace Approved (" + company.name() + ")",
                "Congratulations!\n\nYour institution \"" + company.name() + "\" (Code: " + company.code() + ") has been approved.\n"
                        + "You can now sign in at: " + publicBaseUrl + "/login\n"
                        + "Use your email or institution admin account (you can also reset your password from the login page).\n\n"
                        + "Regards,\nGurukul Tutor Team"
        );
        auditLogService.record("ONBOARDING_REQUEST_APPROVED", company.companyId(), req.getContactEmail(),
                "Approved request #" + requestId + " -> companyId=" + company.companyId() + " (" + company.code() + ")");
        return toDto(saved);
    }

    public OnboardingRequestDto reject(Long requestId, String reviewerUsername) {
        OnboardingRequest req = repository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Onboarding request not found: " + requestId));
        if (req.getStatus() != OnboardingStatus.PENDING) {
            return toDto(req);
        }

        req.setStatus(OnboardingStatus.REJECTED);
        req.setReviewedBy(reviewerUsername);
        req.setReviewedAt(Instant.now());
        OnboardingRequest saved = repository.save(req);

        emailService.sendEmail(
                req.getContactEmail(),
                "Gurukul Tutor - Onboarding Request Update",
                "Hello,\n\nThank you for your interest in Gurukul Tutor for \"" + req.getInstitutionName() + "\".\n"
                        + "At this time we could not approve the request. Please contact support for details.\n\n"
                        + "Regards,\nGurukul Tutor Team"
        );
        auditLogService.record("ONBOARDING_REQUEST_REJECTED", null, req.getContactEmail(),
                "Rejected onboarding request #" + requestId + " for " + req.getInstitutionName());
        return toDto(saved);
    }

    private String generateUniqueCode(String institutionName) {
        String base = institutionName.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "").toUpperCase(Locale.ROOT);
        if (base.length() < 2) {
            base = "INST";
        }
        if (base.length() > 30) {
            base = base.substring(0, 30);
        }
        String candidate = base;
        int suffix = 1;
        while (companyService.existsByCode(candidate)) {
            candidate = base + "_" + suffix++;
        }
        return candidate;
    }

    private OnboardingRequestDto toDto(OnboardingRequest r) {
        return new OnboardingRequestDto(
                r.getId(),
                r.getInstitutionName(),
                r.getContactEmail(),
                r.getStatus(),
                r.getProvisionedCompanyId(),
                r.getProvisionedCompanyCode(),
                r.getReviewedBy(),
                r.getReviewedAt(),
                r.getCreatedAt()
        );
    }
}
