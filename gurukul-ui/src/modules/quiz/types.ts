export type QuizStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'

export type QuestionType = 'SINGLE_CHOICE' | 'MULTI_SELECT'

export type AttemptStatus = 'IN_PROGRESS' | 'SUBMITTED' | 'TIMED_OUT'

export type DifficultyRating = 'EASY' | 'MEDIUM' | 'HARD'

export interface QuizOptionDto {
  optionId: string
  text: string
}

export interface QuizQuestionDto {
  questionId: string
  prompt: string
  type: QuestionType
  options: QuizOptionDto[]
  correctOptionIds: string[]
  marks: number
  explanation?: string | null
}

export interface UpsertQuizRequest {
  courseId?: string
  title: string
  description?: string
  category?: string
  tags?: string[]
  status?: QuizStatus
  durationMinutes: number
  passingPercentage: number
  maxAttempts: number
  negativeMarkingFactor: number
  shuffleQuestions: boolean
  shuffleOptions: boolean
  showResultsImmediately: boolean
  questions: QuizQuestionDto[]
}

export interface QuizDto {
  quizId: string
  companyId: number
  createdByUserId: string
  createdByUsername: string
  courseId?: string
  title: string
  description?: string
  category?: string
  tags?: string[]
  status: QuizStatus
  durationMinutes: number
  passingPercentage: number
  maxAttempts: number
  negativeMarkingFactor: number
  shuffleQuestions: boolean
  shuffleOptions: boolean
  showResultsImmediately: boolean
  totalMarks: number
  questionCount: number
  questions: QuizQuestionDto[]
  createdAt?: string
  updatedAt?: string
}

export interface QuizSummaryDto {
  quizId: string
  companyId: number
  createdByUsername: string
  courseId?: string
  title: string
  description?: string
  category?: string
  tags?: string[]
  status: QuizStatus
  durationMinutes: number
  passingPercentage: number
  maxAttempts: number
  totalMarks: number
  questionCount: number
  createdAt?: string
  updatedAt?: string
}

export interface QuizAttemptStartDto {
  attemptId: string
  quizId: string
  quizTitle: string
  attemptNumber: number
  durationMinutes: number
  totalMarks: number
  passingPercentage: number
  startedAt: string
  expiresAt: string
  questions: QuizQuestionDto[]
  savedAnswers: Record<string, string[]>
}

export interface QuestionResultDto {
  questionId: string
  prompt: string
  selectedOptionIds: string[]
  correctOptionIds: string[]
  correct: boolean
  earnedMarks: number
  maxMarks: number
  explanation?: string | null
}

export interface QuizAttemptResultDto {
  attemptId: string
  quizId: string
  quizTitle: string
  userId: string
  username: string
  attemptNumber: number
  status: AttemptStatus
  resultsVisible: boolean
  earnedMarks: number | null
  totalMarks: number | null
  percentage: number | null
  passed: boolean | null
  correctCount: number | null
  wrongCount: number | null
  unansweredCount: number | null
  timeTakenSeconds: number
  startedAt: string
  submittedAt: string
  questionResults: QuestionResultDto[]
}

export interface QuizAnalyticsDto {
  quizId: string
  quizTitle: string
  totalAttempts: number
  passedAttempts: number
  passRatePercentage: number
  averagePercentage: number
  highestPercentage: number
  lowestPercentage: number
  averageTimeTakenSeconds: number
}

export interface QuizReviewDto {
  reviewId: string
  quizId: string
  companyId: number
  userId: string
  username: string
  rating: number
  difficulty: DifficultyRating
  comment: string
  teacherResponse?: string | null
  respondedByUsername?: string | null
  respondedAt?: string | null
  createdAt?: string
  updatedAt?: string
}

export interface QuizReviewSummaryDto {
  quizId: string
  averageRating: number
  totalReviews: number
  difficultyDistribution: Record<DifficultyRating, number>
  reviews: QuizReviewDto[]
}

export interface CreateReviewRequest {
  rating: number
  difficulty: DifficultyRating
  comment: string
}

export interface TeacherReviewResponseRequest {
  teacherResponse: string
}
