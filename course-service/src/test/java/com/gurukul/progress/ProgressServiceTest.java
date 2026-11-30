package com.gurukul.progress;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.course.CourseService;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.EnrollmentProgressDto;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Progress & Certificate Integration Tests")
class ProgressServiceTest {

    private static final Long COMPANY_1 = 1L;
    private static final Long COMPANY_2 = 2L;

    @Autowired
    private ProgressService progressService;

    @Autowired
    private CourseService courseService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private CourseDto courseWithLessons;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("enrollment_progress");

        courseWithLessons = courseService.create(COMPANY_1, new CreateCourseRequest(
                "DSA Bootcamp",
                "Algorithms",
                new BigDecimal("49.00"),
                SubscriptionPackage.GOLD,
                CourseStatus.PUBLISHED,
                "CS",
                "College",
                List.of("DSA"),
                List.of(new CourseModuleDto("m1", "Basics", 1, List.of(
                        new LessonDto("l1", "Arrays", LessonType.VIDEO, 20, true),
                        new LessonDto("l2", "Linked Lists", LessonType.PDF, 15, false)
                )))
        ));
    }

    @Test
    @DisplayName("Should track lesson progress and issue certificate when all lessons are completed")
    void shouldTrackProgressAndIssueCertificate() {
        String userId = "student-progress-1";

        EnrollmentProgressDto half = progressService.completeLesson(userId, COMPANY_1, courseWithLessons.courseId(), "l1");
        assertThat(half.progressPercent()).isEqualTo(50.0);
        assertThat(half.completed()).isFalse();
        assertThat(half.certificateId()).isNull();

        EnrollmentProgressDto done = progressService.completeLesson(userId, COMPANY_1, courseWithLessons.courseId(), "l2");
        assertThat(done.progressPercent()).isEqualTo(100.0);
        assertThat(done.completed()).isTrue();
        assertThat(done.certificateId()).startsWith("CERT-");
        assertThat(done.completedAt()).isNotNull();
    }

    @Test
    @DisplayName("Should reject cross-company progress updates and unknown lessons")
    void shouldRejectCrossCompanyOrInvalidLesson() {
        assertThatThrownBy(() -> progressService.completeLesson("other-user", COMPANY_2, courseWithLessons.courseId(), "l1"))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> progressService.completeLesson("student-1", COMPANY_1, courseWithLessons.courseId(), "unknown-lesson"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should record passed course quiz IDs idempotently on enrollment progress")
    void shouldRecordQuizPassed() {
        String userId = "student-quiz-1";

        EnrollmentProgressDto first = progressService.recordQuizPassed(userId, COMPANY_1, courseWithLessons.courseId(), "quiz-1");
        assertThat(first.passedQuizIds()).containsExactly("quiz-1");
        assertThat(first.totalLessons()).isEqualTo(2);

        EnrollmentProgressDto second = progressService.recordQuizPassed(userId, COMPANY_1, courseWithLessons.courseId(), "quiz-2");
        assertThat(second.passedQuizIds()).containsExactlyInAnyOrder("quiz-1", "quiz-2");

        // Re-recording quiz-1 is idempotent
        EnrollmentProgressDto repeat = progressService.recordQuizPassed(userId, COMPANY_1, courseWithLessons.courseId(), "quiz-1");
        assertThat(repeat.passedQuizIds()).containsExactlyInAnyOrder("quiz-1", "quiz-2");
    }
}
