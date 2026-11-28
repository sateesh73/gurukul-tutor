package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface CourseService {
    CourseDto create(CreateCourseRequest request);
    List<CourseDto> findAll();
    Page<CourseDto> findAll(Pageable pageable);
    CourseDto findById(String courseId);
    List<CourseDto> findBySubscriptionPackage(SubscriptionPackage subscriptionPackage);
    CourseDto update(String courseId, CreateCourseRequest request);
    void delete(String courseId);
}
