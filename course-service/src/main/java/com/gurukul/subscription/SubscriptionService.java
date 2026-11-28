package com.gurukul.subscription;

import com.gurukul.dto.BulkAssignRequest;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.PackagePlanDto;
import com.gurukul.dto.PurchaseOrderDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;
import com.gurukul.dto.UpsertPackagePlanRequest;

import java.util.List;

public interface SubscriptionService {
    SubscriptionDto subscribeToPackage(String userId, Long companyId, SubscribePackageRequest request);
    SubscriptionDto purchaseCourse(String userId, Long companyId, String courseId);
    SubscriptionDto cancelPackage(String userId, Long companyId);
    SubscriptionDto getMySubscription(String userId, Long companyId);
    List<CourseDto> getAccessibleCourses(String userId, Long companyId);
    boolean hasAccessToCourse(String userId, Long companyId, String courseId);
    PackagePlanDto upsertPackagePlan(Long companyId, UpsertPackagePlanRequest request);
    List<PackagePlanDto> getCompanyPackagePlans(Long companyId);
    List<SubscriptionDto> bulkAssign(Long companyId, BulkAssignRequest request);
    List<PurchaseOrderDto> getMyOrders(String userId, Long companyId);
}
