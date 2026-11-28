package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface CourseService {
    CourseDto create(Long companyId, CreateCourseRequest request);
    CourseDto create(Long companyId, String creatorUserId, CreateCourseRequest request);
    List<CourseDto> findAllByCompany(Long companyId);
    List<CourseDto> findPublishedByCompany(Long companyId);
    Page<CourseDto> findAllByCompany(Long companyId, Pageable pageable);
    Page<CourseDto> findPublishedByCompany(Long companyId, Pageable pageable);
    CourseDto findById(Long companyId, String courseId);
    CourseDto findById(Long companyId, String courseId, boolean includeUnpublished);
    List<CourseDto> findByCompanyAndSubscriptionPackage(Long companyId, SubscriptionPackage subscriptionPackage, boolean includeUnpublished);
    List<CourseDto> findByCompanyAndBatchId(Long companyId, String batchId, boolean includeUnpublished);
    CourseDto update(Long companyId, String courseId, CreateCourseRequest request);
    CourseDto update(Long companyId, String courseId, String callerUserId, boolean canManageAll, CreateCourseRequest request);
    CourseDto updateStatus(Long companyId, String courseId, CourseStatus status);
    CourseDto updateStatus(Long companyId, String courseId, String callerUserId, boolean canManageAll, CourseStatus status);
    void delete(Long companyId, String courseId);
    void delete(Long companyId, String courseId, String callerUserId, boolean canManageAll);
}
