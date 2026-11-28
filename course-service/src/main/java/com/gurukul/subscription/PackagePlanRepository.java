package com.gurukul.subscription;

import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface PackagePlanRepository extends MongoRepository<PackagePlan, String> {

    Optional<PackagePlan> findByCompanyIdAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage);

    List<PackagePlan> findByCompanyIdAndActiveTrue(Long companyId);
}
