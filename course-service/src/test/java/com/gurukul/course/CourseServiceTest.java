package com.gurukul.course;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CourseModuleDto;
import com.gurukul.dto.CourseStatus;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.LessonDto;
import com.gurukul.dto.LessonType;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Course Service Integration Tests")
class CourseServiceTest {

    private static final Long COMPANY_1 = 1L;
    private static final Long COMPANY_2 = 2L;

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseRepository courseRepository;

    @BeforeEach
    void cleanUp() {
        courseRepository.deleteAll();
    }

    @Test
    @DisplayName("Should create, find, update, and delete a course within company scope")
    void shouldPerformCrudOperations() {
        CreateCourseRequest createReq = new CreateCourseRequest(
                "Spring Boot Mastery",
                "Deep dive into Spring Boot 4",
                new BigDecimal("49.99"),
                SubscriptionPackage.GOLD
        );

        CourseDto created = courseService.create(COMPANY_1, createReq);
        assertThat(created.courseId()).isNotBlank();
        assertThat(created.companyId()).isEqualTo(COMPANY_1);
        assertThat(created.name()).isEqualTo("Spring Boot Mastery");
        assertThat(created.subscriptionPackage()).isEqualTo(SubscriptionPackage.GOLD);

        CourseDto fetched = courseService.findById(COMPANY_1, created.courseId());
        assertThat(fetched.price()).isEqualByComparingTo("49.99");

        CreateCourseRequest updateReq = new CreateCourseRequest(
                "Spring Boot Mastery v2",
                "Updated syllabus",
                new BigDecimal("59.99"),
                SubscriptionPackage.PLATINUM
        );
        CourseDto updated = courseService.update(COMPANY_1, created.courseId(), updateReq);
        assertThat(updated.name()).isEqualTo("Spring Boot Mastery v2");
        assertThat(updated.subscriptionPackage()).isEqualTo(SubscriptionPackage.PLATINUM);

        courseService.delete(COMPANY_1, created.courseId());
        assertThatThrownBy(() -> courseService.findById(COMPANY_1, created.courseId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should isolate courses between companies and allow same course name in different companies")
    void shouldIsolateCoursesBetweenCompanies() {
        CreateCourseRequest req = new CreateCourseRequest("Java 101", "Intro", new BigDecimal("29.00"), SubscriptionPackage.SILVER);
        CourseDto company1Course = courseService.create(COMPANY_1, req);
        CourseDto company2Course = courseService.create(COMPANY_2, req);

        assertThat(courseService.findAllByCompany(COMPANY_1)).hasSize(1);
        assertThat(courseService.findAllByCompany(COMPANY_2)).hasSize(1);
        assertThat(company1Course.courseId()).isNotEqualTo(company2Course.courseId());

        assertThatThrownBy(() -> courseService.findById(COMPANY_2, company1Course.courseId()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> courseService.update(COMPANY_2, company1Course.courseId(), req))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> courseService.delete(COMPANY_2, company1Course.courseId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Should default subscriptionPackage to NONE for standalone courses and filter by company and package")
    void shouldDefaultToNoneAndFilterByPackage() {
        courseService.create(COMPANY_1, new CreateCourseRequest("Standalone DSA", "Sold independently", new BigDecimal("29.00"), null));
        courseService.create(COMPANY_1, new CreateCourseRequest("Java Fundamentals", "Silver tier", new BigDecimal("19.00"), SubscriptionPackage.SILVER));
        courseService.create(COMPANY_2, new CreateCourseRequest("Other Company Silver", "Silver tier", new BigDecimal("19.00"), SubscriptionPackage.SILVER));

        List<CourseDto> standalone = courseService.findByCompanyAndSubscriptionPackage(COMPANY_1, SubscriptionPackage.NONE, true);
        assertThat(standalone).hasSize(1);
        assertThat(standalone.getFirst().name()).isEqualTo("Standalone DSA");

        List<CourseDto> silver = courseService.findByCompanyAndSubscriptionPackage(COMPANY_1, SubscriptionPackage.SILVER, true);
        assertThat(silver).hasSize(1);
        assertThat(silver.getFirst().name()).isEqualTo("Java Fundamentals");
    }

    @Test
    @DisplayName("Should reject duplicate course names within the same company")
    void shouldRejectDuplicateCourseNameInSameCompany() {
        CreateCourseRequest req = new CreateCourseRequest("Microservices 101", "Intro", new BigDecimal("39.00"), SubscriptionPackage.NONE);
        courseService.create(COMPANY_1, req);

        assertThatThrownBy(() -> courseService.create(COMPANY_1, req))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    @DisplayName("Should support DRAFT/PUBLISHED lifecycle, modules, lessons, and institute taxonomy")
    void shouldSupportCurriculumAndLifecycle() {
        List<CourseModuleDto> modules = List.of(
                new CourseModuleDto("mod-1", "Introduction", 1, List.of(
                        new LessonDto("les-1", "Welcome Video", LessonType.VIDEO, 10, true),
                        new LessonDto("les-2", "Course Notes", LessonType.PDF, 15, false)
                ))
        );
        CreateCourseRequest draftReq = new CreateCourseRequest(
                "Physics Class 10",
                "CBSE Physics",
                new BigDecimal("199.00"),
                SubscriptionPackage.SILVER,
                null,
                "Science",
                "Grade 10",
                List.of("CBSE", "Physics"),
                modules
        );

        CourseDto draft = courseService.create(COMPANY_1, draftReq);
        assertThat(draft.status()).isEqualTo(CourseStatus.DRAFT);
        assertThat(draft.category()).isEqualTo("Science");
        assertThat(draft.targetGroup()).isEqualTo("Grade 10");
        assertThat(draft.tags()).containsExactly("CBSE", "Physics");
        assertThat(draft.modules()).hasSize(1);
        assertThat(draft.modules().getFirst().lessons()).hasSize(2);

        // Hidden from student (includeUnpublished = false) while DRAFT
        assertThat(courseService.findPublishedByCompany(COMPANY_1)).isEmpty();
        assertThatThrownBy(() -> courseService.findById(COMPANY_1, draft.courseId(), false))
                .isInstanceOf(ResourceNotFoundException.class);

        // Publish and verify visible
        CourseDto published = courseService.updateStatus(COMPANY_1, draft.courseId(), CourseStatus.PUBLISHED);
        assertThat(published.status()).isEqualTo(CourseStatus.PUBLISHED);
        assertThat(courseService.findPublishedByCompany(COMPANY_1)).hasSize(1);
        assertThat(courseService.findById(COMPANY_1, draft.courseId(), false).courseId()).isEqualTo(draft.courseId());
    }
}
