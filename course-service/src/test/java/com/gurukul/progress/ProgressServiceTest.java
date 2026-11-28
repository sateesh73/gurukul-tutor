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
import com.gurukul.dto.SubscribePackageRequest;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.ResourceNotFoundException;
import com.gurukul.subscription.SubscriptionService;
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

    @Autowired
    private ProgressService progressService;

    @Autowired
    private CourseService courseService;

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private CourseDto courseWithLessons;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("courses");
        mongoTemplate.dropCollection("subscriptions");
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
        subscriptionService.subscribeToPackage(userId, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));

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
    @DisplayName("Should reject lesson completion without active subscription/purchase or for unknown lesson")
    void shouldRejectUnauthorizedOrInvalidLesson() {
        String unsubscribed = "student-no-sub";
        assertThatThrownBy(() -> progressService.completeLesson(unsubscribed, COMPANY_1, courseWithLessons.courseId(), "l1"))
                .isInstanceOf(AccessDeniedException.class);

        subscriptionService.subscribeToPackage(unsubscribed, COMPANY_1, new SubscribePackageRequest(SubscriptionPackage.GOLD, 30));
        assertThatThrownBy(() -> progressService.completeLesson(unsubscribed, COMPANY_1, courseWithLessons.courseId(), "unknown-lesson"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
