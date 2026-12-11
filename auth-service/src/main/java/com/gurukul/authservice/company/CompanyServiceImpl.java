package com.gurukul.authservice.company;

import com.gurukul.authservice.audit.AuditLogService;
import com.gurukul.authservice.dto.CompanyDto;
import com.gurukul.authservice.dto.CreateCompanyRequest;
import com.gurukul.authservice.exception.DuplicateResourceException;
import com.gurukul.authservice.exception.ResourceNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
class CompanyServiceImpl implements CompanyService {

    private final CompanyRepository companyRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "companies:all", allEntries = true),
            @CacheEvict(cacheNames = "companies:byId", allEntries = true),
            @CacheEvict(cacheNames = "companies:exists", allEntries = true)
    })
    public CompanyDto create(CreateCompanyRequest request) {
        if (companyRepository.existsByCode(request.code())) {
            throw new DuplicateResourceException("Company code already exists: " + request.code());
        }
        Company company = Company.builder()
                .name(request.name())
                .code(request.code())
                .build();
        Company saved = companyRepository.save(company);

        // Publish domain event to automatically provision the default company admin user
        eventPublisher.publishEvent(new CompanyCreatedEvent(
                saved.getCompanyId(),
                saved.getName(),
                saved.getCode(),
                request.adminEmail(),
                request.adminPassword()
        ));
        auditLogService.record("COMPANY_CREATED", saved.getCompanyId(), saved.getCode(), "Created company " + saved.getName());

        return toDto(saved);
    }

    @Override
    @Cacheable(cacheNames = "companies:all", key = "'all'")
    public List<CompanyDto> findAll() {
        return companyRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Page<CompanyDto> findAll(Pageable pageable) {
        return companyRepository.findAll(pageable)
                .map(this::toDto);
    }

    @Override
    @Cacheable(cacheNames = "companies:byId", key = "#companyId")
    public CompanyDto findById(Long companyId) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));
        return toDto(company);
    }

    @Override
    public Optional<CompanyDto> findByCode(String code) {
        return companyRepository.findByCode(code).map(this::toDto);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "companies:all", allEntries = true),
            @CacheEvict(cacheNames = "companies:byId", key = "#companyId"),
            @CacheEvict(cacheNames = "companies:exists", key = "#companyId")
    })
    public CompanyDto update(Long companyId, CreateCompanyRequest request) {
        Company existing = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));

        if (!existing.getCode().equals(request.code()) && companyRepository.existsByCode(request.code())) {
            throw new DuplicateResourceException("Company code already exists: " + request.code());
        }

        existing.setName(request.name());
        existing.setCode(request.code());
        Company updated = companyRepository.save(existing);
        auditLogService.record("COMPANY_UPDATED", updated.getCompanyId(), updated.getCode(), "Updated company " + updated.getName());
        return toDto(updated);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = "companies:all", allEntries = true),
            @CacheEvict(cacheNames = "companies:byId", key = "#companyId"),
            @CacheEvict(cacheNames = "companies:exists", key = "#companyId")
    })
    public void delete(Long companyId) {
        if (!companyRepository.existsById(companyId)) {
            throw new ResourceNotFoundException("Company not found with id: " + companyId);
        }
        companyRepository.deleteById(companyId);
        auditLogService.record("COMPANY_DELETED", companyId, String.valueOf(companyId), "Deleted company #" + companyId);
    }

    @Override
    @Cacheable(cacheNames = "companies:exists", key = "#companyId")
    public boolean existsById(Long companyId) {
        return companyRepository.existsById(companyId);
    }

    @Override
    public boolean existsByCode(String code) {
        return companyRepository.existsByCode(code);
    }

    @Override
    public Long createCompany(String name, String code) {
        CompanyDto dto = create(new CreateCompanyRequest(name, code));
        return dto.companyId();
    }

    private CompanyDto toDto(Company company) {
        return new CompanyDto(
                company.getCompanyId(),
                company.getName(),
                company.getCode(),
                company.getCreatedAt(),
                company.getUpdatedAt()
        );
    }
}