package com.gurukul.subscription;

import com.gurukul.dto.CheckoutOrderDto;
import com.gurukul.dto.CompanySubscriptionDto;
import com.gurukul.dto.CreateCheckoutRequest;
import com.gurukul.dto.EnrollCompanyProductRequest;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.StudentPurchaseItemRequest;
import com.gurukul.dto.StudentSubscribePackageRequest;
import com.gurukul.dto.StudentSubscriptionDto;
import com.gurukul.dto.SubscriptionPackage;

import java.util.List;

public interface SubscriptionService {
    // Company-level (B2B) product subscriptions
    CompanySubscriptionDto enrollCompanyProduct(Long companyId, String actorUserId, EnrollCompanyProductRequest request);
    CompanySubscriptionDto cancelCompanyProduct(Long companyId, String productCode);
    List<CompanySubscriptionDto> getCompanySubscriptions(Long companyId);
    boolean isCompanyProductActive(Long companyId, String productCode);
    int cancelAllByCompany(Long companyId);

    // Student-level (B2C) subscriptions under a company's acquired product
    StudentSubscriptionDto subscribeStudentPackage(String userId, Long companyId, StudentSubscribePackageRequest request);
    StudentSubscriptionDto purchaseStudentItem(String userId, Long companyId, StudentPurchaseItemRequest request);
    StudentSubscriptionDto cancelStudentPackage(String userId, Long companyId, String productCode);
    List<StudentSubscriptionDto> getStudentSubscriptions(String userId, Long companyId);
    boolean hasStudentItemAccess(String userId, Long companyId, String productCode, String itemId, SubscriptionPackage itemPackage);

    // Order audit history & checkout
    List<PurchaseOrderDto> getMyOrders(String userId, Long companyId);
    CheckoutOrderDto createCheckout(String userId, Long companyId, CreateCheckoutRequest request);
    CheckoutOrderDto confirmCheckout(String userId, Long companyId, String orderId, String paymentReference);
}
