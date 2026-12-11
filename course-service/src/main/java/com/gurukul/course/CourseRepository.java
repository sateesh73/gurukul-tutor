package com.gurukul.course;

import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * JPA repository for company-scoped Course entities.
 * Package-protected within the course feature package.
 */
interface CourseRepository extends JpaRepository<Course, String> {

    List<Course> findByCompanyId(Long companyId);

    Page<Course> findByCompanyId(Long companyId, Pageable pageable);

    List<Course> findByCompanyIdAndStatus(Long companyId, CourseStatus status);

    Page<Course> findByCompanyIdAndStatus(Long companyId, CourseStatus status, Pageable pageable);

    List<Course> findByCompanyIdAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage);

    List<Course> findByCompanyIdAndStatusAndSubscriptionPackage(Long companyId, CourseStatus status, SubscriptionPackage subscriptionPackage);

    @Query("select distinct c from Course c join c.batchIds b where c.companyId = :companyId and b = :batchId")
    List<Course> findByCompanyIdAndBatchIdsContaining(@Param("companyId") Long companyId, @Param("batchId") String batchId);

    @Query("select distinct c from Course c join c.batchIds b where c.companyId = :companyId and c.status = :status and b = :batchId")
    List<Course> findByCompanyIdAndStatusAndBatchIdsContaining(@Param("companyId") Long companyId, @Param("status") CourseStatus status, @Param("batchId") String batchId);

    boolean existsByCompanyIdAndNameIgnoreCase(Long companyId, String name);

    boolean existsByCompanyIdAndNameIgnoreCaseAndCourseIdNot(Long companyId, String name, String courseId);
}
