package com.gurukul.subscription;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionDto;

import java.util.List;

public interface SubscriptionService {
    SubscriptionDto subscribeToPackage(String userId, SubscribePackageRequest request);
    SubscriptionDto purchaseCourse(String userId, String courseId);
    SubscriptionDto cancelPackage(String userId);
    SubscriptionDto getMySubscription(String userId);
    List<CourseDto> getAccessibleCourses(String userId);
    boolean hasAccessToCourse(String userId, String courseId);
}
