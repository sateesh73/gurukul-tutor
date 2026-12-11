package com.gurukul.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, String> {

    List<PurchaseOrder> findByUserIdAndCompanyIdOrderByCreatedAtDesc(String userId, Long companyId);
}
