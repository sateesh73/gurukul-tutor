package com.gurukul.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface CompanySubscriptionRepository extends JpaRepository<CompanySubscription, String> {

    Optional<CompanySubscription> findByCompanyIdAndProductCodeIgnoreCase(Long companyId, String productCode);

    List<CompanySubscription> findByCompanyId(Long companyId);
}
