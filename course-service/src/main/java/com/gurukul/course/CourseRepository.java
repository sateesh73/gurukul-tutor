package com.gurukul.course;

import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * MongoDB repository for company-scoped Course documents.
 * Package-protected within the course feature package.
 */
interface CourseRepository extends MongoRepository<Course, String> {

    List<Course> findByCompanyId(Long companyId);

    Page<Course> findByCompanyId(Long companyId, Pageable pageable);

    List<Course> findByCompanyIdAndStatus(Long companyId, CourseStatus status);

    Page<Course> findByCompanyIdAndStatus(Long companyId, CourseStatus status, Pageable pageable);

    List<Course> findByCompanyIdAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage);

    List<Course> findByCompanyIdAndStatusAndSubscriptionPackage(Long companyId, CourseStatus status, SubscriptionPackage subscriptionPackage);

    List<Course> findByCompanyIdAndBatchIdsContaining(Long companyId, String batchId);

    List<Course> findByCompanyIdAndStatusAndBatchIdsContaining(Long companyId, CourseStatus status, String batchId);

    boolean existsByCompanyIdAndNameIgnoreCase(Long companyId, String name);

    boolean existsByCompanyIdAndNameIgnoreCaseAndCourseIdNot(Long companyId, String name, String courseId);
}
