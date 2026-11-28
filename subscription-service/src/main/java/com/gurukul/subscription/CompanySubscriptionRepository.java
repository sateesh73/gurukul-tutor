package com.gurukul.subscription;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface CompanySubscriptionRepository extends MongoRepository<CompanySubscription, String> {

    Optional<CompanySubscription> findByCompanyIdAndProductCodeIgnoreCase(Long companyId, String productCode);

    List<CompanySubscription> findByCompanyId(Long companyId);
}
