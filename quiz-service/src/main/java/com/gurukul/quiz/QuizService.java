package com.gurukul.quiz;

import com.gurukul.client.CourseClient;
import com.gurukul.dto.*;
import com.gurukul.exception.BadRequestException;
import com.gurukul.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

@Service
@RequiredArgsConstructor
public class QuizService {

    private final QuizRepository quizRepository;
    private final CourseClient courseClient;

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public QuizDto create(Long companyId, String userId, String username, UpsertQuizRequest request) {
        String normalizedCourseId = normalizeCourseId(request.courseId());
        courseClient.validateCourseExists(normalizedCourseId);
        List<Quiz.QuizQuestion> normalizedQuestions = normalizeAndValidateQuestions(request.questions());
        int totalMarks = normalizedQuestions.stream().mapToInt(Quiz.QuizQuestion::getMarks).sum();

        Quiz quiz = Quiz.builder()
                .companyId(companyId)
                .createdByUserId(userId)
                .createdByUsername(username)
                .courseId(normalizedCourseId)
                .title(request.title().trim())
                .description(request.description())
                .category(request.category())
                .tags(request.tags() != null ? new ArrayList<>(request.tags()) : new ArrayList<>())
                .status(request.status() != null ? request.status() : QuizStatus.DRAFT)
                .durationMinutes(request.durationMinutes())
                .passingPercentage(request.passingPercentage())
                .maxAttempts(request.maxAttempts())
                .negativeMarkingFactor(request.negativeMarkingFactor())
                .shuffleQuestions(request.shuffleQuestions())
                .shuffleOptions(request.shuffleOptions())
                .showResultsImmediately(request.showResultsImmediately() == null || request.showResultsImmediately())
                .totalMarks(totalMarks)
                .questionCount(normalizedQuestions.size())
                .questions(normalizedQuestions)
                .build();

        return toDto(quizRepository.save(quiz), true);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public QuizDto update(Long companyId, String quizId, String userId, UpsertQuizRequest request) {
        Quiz quiz = getOwnedQuiz(companyId, quizId, userId);
        String normalizedCourseId = normalizeCourseId(request.courseId());
        courseClient.validateCourseExists(normalizedCourseId);
        List<Quiz.QuizQuestion> normalizedQuestions = normalizeAndValidateQuestions(request.questions());
        int totalMarks = normalizedQuestions.stream().mapToInt(Quiz.QuizQuestion::getMarks).sum();

        quiz.setCourseId(normalizedCourseId);
        quiz.setTitle(request.title().trim());
        quiz.setDescription(request.description());
        quiz.setCategory(request.category());
        quiz.setTags(request.tags() != null ? new ArrayList<>(request.tags()) : new ArrayList<>());
        if (request.status() != null) {
            quiz.setStatus(request.status());
        }
        quiz.setDurationMinutes(request.durationMinutes());
        quiz.setPassingPercentage(request.passingPercentage());
        quiz.setMaxAttempts(request.maxAttempts());
        quiz.setNegativeMarkingFactor(request.negativeMarkingFactor());
        quiz.setShuffleQuestions(request.shuffleQuestions());
        quiz.setShuffleOptions(request.shuffleOptions());
        if (request.showResultsImmediately() != null) {
            quiz.setShowResultsImmediately(request.showResultsImmediately());
        }
        quiz.setTotalMarks(totalMarks);
        quiz.setQuestionCount(normalizedQuestions.size());
        quiz.setQuestions(normalizedQuestions);

        return toDto(quizRepository.save(quiz), true);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public QuizDto updateStatus(Long companyId, String quizId, String userId, QuizStatus status) {
        Quiz quiz = getOwnedQuiz(companyId, quizId, userId);
        quiz.setStatus(status);
        return toDto(quizRepository.save(quiz), true);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public void delete(Long companyId, String quizId, String userId) {
        Quiz quiz = getOwnedQuiz(companyId, quizId, userId);
        quizRepository.delete(quiz);
    }

    @Cacheable(cacheNames = "quizzes:byId", key = "#companyId + ':' + #quizId + ':' + #isTeacher")
    public QuizDto findById(Long companyId, String quizId, boolean isTeacher) {
        Quiz quiz = getQuizEntity(companyId, quizId);
        if (!isTeacher && quiz.getStatus() != QuizStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Quiz not found: " + quizId);
        }
        return toDto(quiz, isTeacher);
    }

    @Cacheable(cacheNames = "quizzes:byCompany", key = "#companyId + ':' + (#courseId == null ? '' : #courseId) + ':' + #isTeacher")
    public List<QuizSummaryDto> findAll(Long companyId, String courseId, boolean isTeacher) {
        List<Quiz> quizzes;
        if (StringUtils.hasText(courseId)) {
            quizzes = isTeacher
                    ? quizRepository.findByCompanyIdAndCourseId(companyId, courseId)
                    : quizRepository.findByCompanyIdAndCourseIdAndStatus(companyId, courseId, QuizStatus.PUBLISHED);
        } else {
            quizzes = isTeacher
                    ? quizRepository.findByCompanyId(companyId)
                    : quizRepository.findByCompanyIdAndStatus(companyId, QuizStatus.PUBLISHED);
        }
        return quizzes.stream().map(this::toSummaryDto).toList();
    }

    public Page<QuizSummaryDto> findAllPaged(Long companyId, boolean isTeacher, Pageable pageable) {
        Page<Quiz> page = isTeacher
                ? quizRepository.findByCompanyId(companyId, pageable)
                : quizRepository.findByCompanyIdAndStatus(companyId, QuizStatus.PUBLISHED, pageable);
        return page.map(this::toSummaryDto);
    }

    public QuizDto getQuizForInternalUse(Long companyId, String quizId) {
        return toDto(getQuizEntity(companyId, quizId), true);
    }

    public QuizDto getOwnedQuizDto(Long companyId, String quizId, String userId) {
        return toDto(getOwnedQuiz(companyId, quizId, userId), true);
    }

    public Map<String, Boolean> getShowResultsImmediatelyMap(Long companyId, Collection<String> quizIds) {
        if (quizIds == null || quizIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Boolean> result = new HashMap<>();
        for (Quiz quiz : quizRepository.findByCompanyIdAndQuizIdIn(companyId, quizIds)) {
            result.put(quiz.getQuizId(), quiz.isShowResultsImmediately());
        }
        return result;
    }

    private String normalizeCourseId(String courseId) {
        return StringUtils.hasText(courseId) ? courseId.trim() : null;
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public int archiveByCompany(Long companyId) {
        return archiveList(quizRepository.findByCompanyId(companyId));
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "quizzes:byCompany", allEntries = true),
            @CacheEvict(cacheNames = "quizzes:byId", allEntries = true)
    })
    public int archiveByCompanyAndCourse(Long companyId, String courseId) {
        return archiveList(quizRepository.findByCompanyIdAndCourseId(companyId, courseId));
    }

    private int archiveList(List<Quiz> quizzes) {
        int archived = 0;
        for (Quiz q : quizzes) {
            if (q.getStatus() != QuizStatus.ARCHIVED) {
                q.setStatus(QuizStatus.ARCHIVED);
                quizRepository.save(q);
                archived++;
            }
        }
        return archived;
    }

    Quiz getQuizEntity(Long companyId, String quizId) {
        return quizRepository.findByQuizIdAndCompanyId(quizId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found: " + quizId));
    }

    Quiz getOwnedQuiz(Long companyId, String quizId, String userId) {
        Quiz quiz = getQuizEntity(companyId, quizId);
        if (!Objects.equals(quiz.getCreatedByUserId(), userId)) {
            throw new AccessDeniedException("Access denied: Only the teacher who created this quiz can modify or delete it.");
        }
        return quiz;
    }

    private List<Quiz.QuizQuestion> normalizeAndValidateQuestions(List<QuizQuestionDto> questionDtos) {
        List<Quiz.QuizQuestion> result = new ArrayList<>(questionDtos.size());
        for (QuizQuestionDto qDto : questionDtos) {
            if (qDto.correctOptionIds() == null || qDto.correctOptionIds().isEmpty()) {
                throw new BadRequestException("Question '" + qDto.prompt() + "' must have at least one correctOptionId");
            }
            if (qDto.type() == QuestionType.SINGLE_CHOICE && qDto.correctOptionIds().size() != 1) {
                throw new BadRequestException("SINGLE_CHOICE question '" + qDto.prompt() + "' must have exactly 1 correctOptionId");
            }

            List<Quiz.QuizOption> options = new ArrayList<>(qDto.options().size());
            Set<String> validOptionIds = new HashSet<>();
            for (QuizOptionDto optDto : qDto.options()) {
                String optId = StringUtils.hasText(optDto.optionId())
                        ? optDto.optionId().trim()
                        : UUID.randomUUID().toString();
                if (!validOptionIds.add(optId)) {
                    throw new BadRequestException("Duplicate optionId '" + optId + "' in question '" + qDto.prompt() + "'");
                }
                options.add(Quiz.QuizOption.builder()
                        .optionId(optId)
                        .text(optDto.text().trim())
                        .build());
            }

            for (String correctId : qDto.correctOptionIds()) {
                if (!validOptionIds.contains(correctId)) {
                    throw new BadRequestException("correctOptionId '" + correctId + "' does not match any option in question '" + qDto.prompt() + "'");
                }
            }

            String qId = StringUtils.hasText(qDto.questionId())
                    ? qDto.questionId().trim()
                    : UUID.randomUUID().toString();

            result.add(Quiz.QuizQuestion.builder()
                    .questionId(qId)
                    .prompt(qDto.prompt().trim())
                    .type(qDto.type())
                    .options(options)
                    .correctOptionIds(new LinkedHashSet<>(qDto.correctOptionIds()))
                    .marks(qDto.marks())
                    .explanation(qDto.explanation())
                    .build());
        }
        return result;
    }

    private QuizDto toDto(Quiz quiz, boolean includeAnswerKey) {
        List<QuizQuestionDto> questionDtos = quiz.getQuestions().stream()
                .map(q -> new QuizQuestionDto(
                        q.getQuestionId(),
                        q.getPrompt(),
                        q.getType(),
                        q.getOptions().stream()
                                .map(o -> new QuizOptionDto(o.getOptionId(), o.getText()))
                                .toList(),
                        includeAnswerKey ? q.getCorrectOptionIds() : Set.of(),
                        q.getMarks(),
                        includeAnswerKey ? q.getExplanation() : null
                ))
                .toList();

        return new QuizDto(
                quiz.getQuizId(),
                quiz.getCompanyId(),
                quiz.getCreatedByUserId(),
                quiz.getCreatedByUsername(),
                quiz.getCourseId(),
                quiz.getTitle(),
                quiz.getDescription(),
                quiz.getCategory(),
                quiz.getTags(),
                quiz.getStatus(),
                quiz.getDurationMinutes(),
                quiz.getPassingPercentage(),
                quiz.getMaxAttempts(),
                quiz.getNegativeMarkingFactor(),
                quiz.isShuffleQuestions(),
                quiz.isShuffleOptions(),
                quiz.isShowResultsImmediately(),
                quiz.getTotalMarks(),
                quiz.getQuestionCount(),
                questionDtos,
                quiz.getCreatedAt(),
                quiz.getUpdatedAt()
        );
    }

    private QuizSummaryDto toSummaryDto(Quiz quiz) {
        return new QuizSummaryDto(
                quiz.getQuizId(),
                quiz.getCompanyId(),
                quiz.getCreatedByUsername(),
                quiz.getCourseId(),
                quiz.getTitle(),
                quiz.getDescription(),
                quiz.getCategory(),
                quiz.getTags(),
                quiz.getStatus(),
                quiz.getDurationMinutes(),
                quiz.getPassingPercentage(),
                quiz.getMaxAttempts(),
                quiz.getTotalMarks(),
                quiz.getQuestionCount(),
                quiz.getCreatedAt(),
                quiz.getUpdatedAt()
        );
    }
}
