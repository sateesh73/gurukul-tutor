package com.gurukul.progress;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * JPA repository for EnrollmentProgress entities.
 * Package-protected within the progress feature package.
 */
interface EnrollmentProgressRepository extends JpaRepository<EnrollmentProgress, String> {

    Optional<EnrollmentProgress> findByUserIdAndCompanyIdAndCourseId(String userId, Long companyId, String courseId);

    List<EnrollmentProgress> findByUserIdAndCompanyId(String userId, Long companyId);
}
