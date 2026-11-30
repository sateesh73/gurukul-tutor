package com.gurukul.subscription;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface StudentSubscriptionRepository extends MongoRepository<StudentSubscription, String> {

    Optional<StudentSubscription> findByUserIdAndCompanyIdAndProductCodeIgnoreCase(String userId, Long companyId, String productCode);

    List<StudentSubscription> findByUserIdAndCompanyId(String userId, Long companyId);

    List<StudentSubscription> findByCompanyId(Long companyId);
}
