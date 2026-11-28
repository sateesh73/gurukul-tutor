package com.gurukul.progress;

import com.gurukul.dto.EnrollmentProgressDto;

import java.util.List;

public interface ProgressService {
    EnrollmentProgressDto completeLesson(String userId, Long companyId, String courseId, String lessonId);
    EnrollmentProgressDto getProgress(String userId, Long companyId, String courseId);
    List<EnrollmentProgressDto> getMyProgress(String userId, Long companyId);
}
