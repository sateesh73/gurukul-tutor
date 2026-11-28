package com.gurukul.course;

import com.gurukul.dto.CourseDto;
import com.gurukul.dto.CreateCourseRequest;
import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.exception.DuplicateResourceException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Service implementation for Course CRUD operations.
 * Package-protected within the course feature package.
 */
@Service
@RequiredArgsConstructor
class CourseServiceImpl implements CourseService {

    private final CourseRepository courseRepository;

    @Override
    public CourseDto create(CreateCourseRequest request) {
        String trimmedName = request.name().trim();
        if (courseRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new DuplicateResourceException("Course already exists with name: " + trimmedName);
        }

        LocalDateTime now = LocalDateTime.now();
        Course course = Course.builder()
                .name(trimmedName)
                .description(request.description())
                .price(request.price())
                .subscriptionPackage(request.subscriptionPackage() != null
                        ? request.subscriptionPackage()
                        : SubscriptionPackage.NONE)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toDto(courseRepository.save(course));
    }

    @Override
    public List<CourseDto> findAll() {
        return courseRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Page<CourseDto> findAll(Pageable pageable) {
        return courseRepository.findAll(pageable).map(this::toDto);
    }

    @Override
    public CourseDto findById(String courseId) {
        return courseRepository.findById(courseId)
                .map(this::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    @Override
    public List<CourseDto> findBySubscriptionPackage(SubscriptionPackage subscriptionPackage) {
        return courseRepository.findBySubscriptionPackage(subscriptionPackage).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public CourseDto update(String courseId, CreateCourseRequest request) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        String trimmedName = request.name().trim();
        if (courseRepository.existsByNameIgnoreCaseAndCourseIdNot(trimmedName, courseId)) {
            throw new DuplicateResourceException("Course already exists with name: " + trimmedName);
        }

        course.setName(trimmedName);
        course.setDescription(request.description());
        course.setPrice(request.price());
        course.setSubscriptionPackage(request.subscriptionPackage() != null
                ? request.subscriptionPackage()
                : SubscriptionPackage.NONE);
        course.setUpdatedAt(LocalDateTime.now());

        return toDto(courseRepository.save(course));
    }

    @Override
    public void delete(String courseId) {
        if (!courseRepository.existsById(courseId)) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }
        courseRepository.deleteById(courseId);
    }

    private CourseDto toDto(Course course) {
        return new CourseDto(
                course.getCourseId(),
                course.getName(),
                course.getDescription(),
                course.getPrice(),
                course.getSubscriptionPackage(),
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
    }
}
