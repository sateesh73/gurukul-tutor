package com.gurukul.course;

import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * MongoDB repository for Course documents.
 * Package-protected within the course feature package.
 */
interface CourseRepository extends MongoRepository<Course, String> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndCourseIdNot(String name, String courseId);

    List<Course> findBySubscriptionPackage(SubscriptionPackage subscriptionPackage);
}
