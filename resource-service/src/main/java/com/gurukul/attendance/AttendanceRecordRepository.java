package com.gurukul.attendance;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

interface AttendanceRecordRepository extends MongoRepository<AttendanceRecord, String> {

    List<AttendanceRecord> findByCompanyIdAndCourseIdAndSessionDateOrderByStudentUsernameAsc(
            Long companyId, String courseId, LocalDate sessionDate);

    @Query(value = "{'companyId': ?0, 'courseId': ?1, 'sessionDate': {'$gte': ?2, '$lte': ?3}}", sort = "{'sessionDate': 1}")
    List<AttendanceRecord> findByCompanyIdAndCourseIdAndSessionDateBetweenOrderBySessionDateAsc(
            Long companyId, String courseId, LocalDate start, LocalDate end);

    Optional<AttendanceRecord> findByCompanyIdAndCourseIdAndSessionDateAndStudentUserId(
            Long companyId, String courseId, LocalDate sessionDate, String studentUserId);
}
