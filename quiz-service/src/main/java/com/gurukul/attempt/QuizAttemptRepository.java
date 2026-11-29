package com.gurukul.attempt;

import com.gurukul.dto.AttemptStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface QuizAttemptRepository extends MongoRepository<QuizAttempt, String> {

    Optional<QuizAttempt> findByAttemptIdAndCompanyId(String attemptId, Long companyId);

    Optional<QuizAttempt> findFirstByCompanyIdAndQuizIdAndUserIdAndStatusOrderByStartedAtDesc(
            Long companyId, String quizId, String userId, AttemptStatus status);

    List<QuizAttempt> findByCompanyIdAndQuizIdAndUserIdOrderByAttemptNumberDesc(
            Long companyId, String quizId, String userId);

    List<QuizAttempt> findByCompanyIdAndUserIdOrderByStartedAtDesc(Long companyId, String userId);

    List<QuizAttempt> findByCompanyIdAndQuizIdOrderBySubmittedAtDesc(Long companyId, String quizId);

    long countByCompanyIdAndQuizIdAndUserIdAndStatusIn(
            Long companyId, String quizId, String userId, List<AttemptStatus> statuses);
}
