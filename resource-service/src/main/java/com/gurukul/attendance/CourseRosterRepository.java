package com.gurukul.attendance;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface CourseRosterRepository extends MongoRepository<CourseRosterMember, String> {

    List<CourseRosterMember> findByCompanyIdAndCourseIdOrderByStudentUsernameAsc(Long companyId, String courseId);

    Optional<CourseRosterMember> findByCompanyIdAndCourseIdAndStudentUserId(Long companyId, String courseId, String studentUserId);
}
