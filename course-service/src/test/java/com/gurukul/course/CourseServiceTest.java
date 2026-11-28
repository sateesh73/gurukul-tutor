package com.gurukul.course;

import com.gurukul.TestcontainersConfiguration;
import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DisplayName("Course Service Integration Tests")
class CourseServiceTest {

    @Autowired
    private CourseService courseService;

    @Autowired
    private CourseRepository courseRepository;

    @BeforeEach
    void cleanUp() {
        courseRepository.deleteAll();
    }

    @Test
    @DisplayName("Should create, find, update, and delete a course")
    void shouldPerformCrudOperations() {
        CreateCourseRequest createReq = new CreateCourseRequest(
                "Spring Boot Mastery",
                "Deep dive into Spring Boot 4",
                new BigDecimal("49.99"),
                SubscriptionPackage.GOLD
        );

        CourseDto created = courseService.create(createReq);
        assertThat(created.courseId()).isNotBlank();
        assertThat(created.name()).isEqualTo("Spring Boot Mastery");
        assertThat(created.subscriptionPackage()).isEqualTo(SubscriptionPackage.GOLD);

        CourseDto fetched = courseService.findById(created.courseId());
        assertThat(fetched.price()).isEqualByComparingTo("49.99");

        CreateCourseRequest updateReq = new CreateCourseRequest(
                "Spring Boot Mastery v2",
                "Updated syllabus",
                new BigDecimal("59.99"),
                SubscriptionPackage.PLATINUM
        );
        CourseDto updated = courseService.update(created.courseId(), updateReq);
        assertThat(updated.name()).isEqualTo("Spring Boot Mastery v2");
        assertThat(updated.subscriptionPackage()).isEqualTo(SubscriptionPackage.PLATINUM);

        courseService.delete(created.courseId());
        assertThatThrownBy(() -> courseService.findById(created.courseId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should default subscriptionPackage to NONE for standalone courses and filter by package")
    void shouldDefaultToNoneAndFilterByPackage() {
        courseService.create(new CreateCourseRequest("Standalone DSA", "Sold independently", new BigDecimal("29.00"), null));
        courseService.create(new CreateCourseRequest("Java Fundamentals", "Silver tier", new BigDecimal("19.00"), SubscriptionPackage.SILVER));

        List<CourseDto> standalone = courseService.findBySubscriptionPackage(SubscriptionPackage.NONE);
        assertThat(standalone).hasSize(1);
        assertThat(standalone.getFirst().name()).isEqualTo("Standalone DSA");

        List<CourseDto> silver = courseService.findBySubscriptionPackage(SubscriptionPackage.SILVER);
        assertThat(silver).hasSize(1);
        assertThat(silver.getFirst().name()).isEqualTo("Java Fundamentals");
    }

    @Test
    @DisplayName("Should reject duplicate course names")
    void shouldRejectDuplicateCourseName() {
        CreateCourseRequest req = new CreateCourseRequest("Microservices 101", "Intro", new BigDecimal("39.00"), SubscriptionPackage.NONE);
        courseService.create(req);

        assertThatThrownBy(() -> courseService.create(req))
                .isInstanceOf(DuplicateResourceException.class);
    }
}
