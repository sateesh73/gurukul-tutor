package com.gurukul.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface StudentSubscriptionRepository extends JpaRepository<StudentSubscription, String> {

    Optional<StudentSubscription> findByUserIdAndCompanyIdAndProductCodeIgnoreCase(String userId, Long companyId, String productCode);

    List<StudentSubscription> findByUserIdAndCompanyId(String userId, Long companyId);

    List<StudentSubscription> findByCompanyId(Long companyId);
}
