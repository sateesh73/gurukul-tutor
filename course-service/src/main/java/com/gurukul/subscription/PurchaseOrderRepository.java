package com.gurukul.subscription;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface PurchaseOrderRepository extends MongoRepository<PurchaseOrder, String> {

    List<PurchaseOrder> findByUserIdAndCompanyIdOrderByCreatedAtDesc(String userId, Long companyId);
}
