import { apiClient } from '../../shared/api/apiClient'
import type {
  CreateReviewRequest,
  QuizAnalyticsDto,
  QuizAttemptResultDto,
  QuizAttemptStartDto,
  QuizDto,
  QuizReviewDto,
  QuizReviewSummaryDto,
  QuizStatus,
  QuizSummaryDto,
  TeacherReviewResponseRequest,
  UpsertQuizRequest,
} from './types'

/**
 * Quiz & Exam microservice API module (quiz-service :8043).
 */
export const quizApi = {
  // --- Quiz CRUD ---
  getQuizzes: (courseId?: string) => {
    const qs = courseId ? `?courseId=${encodeURIComponent(courseId)}` : ''
    return apiClient.get<QuizSummaryDto[]>(`/api/v1/quizzes${qs}`)
  },

  getQuizById: (quizId: string) =>
    apiClient.get<QuizDto>(`/api/v1/quizzes/${encodeURIComponent(quizId)}`),

  createQuiz: (req: UpsertQuizRequest) =>
    apiClient.post<QuizDto>('/api/v1/quizzes', req),

  updateQuiz: (quizId: string, req: UpsertQuizRequest) =>
    apiClient.put<QuizDto>(`/api/v1/quizzes/${encodeURIComponent(quizId)}`, req),

  updateQuizStatus: (quizId: string, status: QuizStatus) =>
    apiClient.patch<QuizDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/status?status=${status}`,
    ),

  deleteQuiz: (quizId: string) =>
    apiClient.delete<void>(`/api/v1/quizzes/${encodeURIComponent(quizId)}`),

  // --- Timed Exam Attempts & Scoring ---
  startAttempt: (quizId: string) =>
    apiClient.post<QuizAttemptStartDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/attempts/start`,
    ),

  saveAnswers: (quizId: string, attemptId: string, answers: Record<string, string[]>) =>
    apiClient.put<QuizAttemptStartDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(attemptId)}/answers`,
      { answers },
    ),

  submitAttempt: (
    quizId: string,
    attemptId: string,
    answers?: Record<string, string[]>,
  ) =>
    apiClient.post<QuizAttemptResultDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/attempts/${encodeURIComponent(attemptId)}/submit`,
      answers ? { answers } : undefined,
    ),

  getMyQuizAttempts: (quizId: string) =>
    apiClient.get<QuizAttemptResultDto[]>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/attempts/me`,
    ),

  getAllMyAttempts: () =>
    apiClient.get<QuizAttemptResultDto[]>('/api/v1/quizzes/attempts/me'),

  getQuizAnalytics: (quizId: string) =>
    apiClient.get<QuizAnalyticsDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/analytics`,
    ),

  // --- Reviews & Feedback ---
  getReviews: (quizId: string) =>
    apiClient.get<QuizReviewSummaryDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/reviews`,
    ),

  submitReview: (quizId: string, req: CreateReviewRequest) =>
    apiClient.post<QuizReviewDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/reviews`,
      req,
    ),

  respondToReview: (quizId: string, reviewId: string, req: TeacherReviewResponseRequest) =>
    apiClient.patch<QuizReviewDto>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/reviews/${encodeURIComponent(reviewId)}/response`,
      req,
    ),

  deleteReview: (quizId: string, reviewId: string) =>
    apiClient.delete<void>(
      `/api/v1/quizzes/${encodeURIComponent(quizId)}/reviews/${encodeURIComponent(reviewId)}`,
    ),
}
