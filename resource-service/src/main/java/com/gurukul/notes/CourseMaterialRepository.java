package com.gurukul.notes;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface CourseMaterialRepository extends MongoRepository<CourseMaterial, String> {

    List<CourseMaterial> findByCompanyIdAndCourseIdOrderByCreatedAtDesc(Long companyId, String courseId);

    List<CourseMaterial> findByCompanyIdOrderByCreatedAtDesc(Long companyId);

    Optional<CourseMaterial> findByMaterialIdAndCompanyId(String materialId, Long companyId);
}
