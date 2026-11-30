package com.gurukul.quiz;

import com.gurukul.dto.QuizStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface QuizRepository extends MongoRepository<Quiz, String> {

    List<Quiz> findByCompanyId(Long companyId);

    Page<Quiz> findByCompanyId(Long companyId, Pageable pageable);

    List<Quiz> findByCompanyIdAndStatus(Long companyId, QuizStatus status);

    Page<Quiz> findByCompanyIdAndStatus(Long companyId, QuizStatus status, Pageable pageable);

    List<Quiz> findByCompanyIdAndCourseId(Long companyId, String courseId);

    List<Quiz> findByCompanyIdAndCourseIdAndStatus(Long companyId, String courseId, QuizStatus status);

    Optional<Quiz> findByQuizIdAndCompanyId(String quizId, Long companyId);

    List<Quiz> findByCompanyIdAndQuizIdIn(Long companyId, Collection<String> quizIds);
}
