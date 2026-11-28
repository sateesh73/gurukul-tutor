package com.gurukul.progress;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * MongoDB repository for EnrollmentProgress documents.
 * Package-protected within the progress feature package.
 */
interface EnrollmentProgressRepository extends MongoRepository<EnrollmentProgress, String> {

    Optional<EnrollmentProgress> findByUserIdAndCompanyIdAndCourseId(String userId, Long companyId, String courseId);

    List<EnrollmentProgress> findByUserIdAndCompanyId(String userId, Long companyId);
}
