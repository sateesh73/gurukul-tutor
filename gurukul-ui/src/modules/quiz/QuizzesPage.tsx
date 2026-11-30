import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { courseApi } from '../course/courseApi'
import type { CourseDto } from '../course/types'
import { quizApi } from './quizApi'
import type {
  DifficultyRating,
  QuestionType,
  QuizAnalyticsDto,
  QuizAttemptResultDto,
  QuizAttemptStartDto,
  QuizQuestionDto,
  QuizReviewSummaryDto,
  QuizStatus,
  QuizSummaryDto,
} from './types'

function createBlankQuestion(index: number): QuizQuestionDto {
  const opt1 = `opt-${Date.now()}-${index}-1`
  const opt2 = `opt-${Date.now()}-${index}-2`
  return {
    questionId: `q-${Date.now()}-${index}`,
    prompt: '',
    type: 'SINGLE_CHOICE',
    options: [
      { optionId: opt1, text: '' },
      { optionId: opt2, text: '' },
    ],
    correctOptionIds: [opt1],
    marks: 5,
    explanation: '',
  }
}

export function QuizzesPage() {
  const { user } = useAuth()
  const [searchParams, setSearchParams] = useSearchParams()
  const initialCourseFilter = searchParams.get('courseId') || ''

  const isTeacher = Boolean(
    user &&
      (user.access === 'TEACHER' ||
        user.roles?.some((r) => r.replace(/^ROLE_/i, '').toUpperCase() === 'TEACHER')),
  )

  const [quizzes, setQuizzes] = useState<QuizSummaryDto[]>([])
  const [courses, setCourses] = useState<CourseDto[]>([])
  const [courseFilter, setCourseFilter] = useState<string>(initialCourseFilter)
  const [myAttempts, setMyAttempts] = useState<QuizAttemptResultDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  // Teacher Create/Edit Quiz state
  const [editingQuizId, setEditingQuizId] = useState<string | null>(null)
  const [quizCourseId, setQuizCourseId] = useState<string>(initialCourseFilter)
  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [category, setCategory] = useState('General')
  const [durationMinutes, setDurationMinutes] = useState('20')
  const [passingPercentage, setPassingPercentage] = useState('60')
  const [maxAttempts, setMaxAttempts] = useState('3')
  const [negativeFactor, setNegativeFactor] = useState('0')
  const [shuffleQuestions, setShuffleQuestions] = useState(false)
  const [shuffleOptions, setShuffleOptions] = useState(false)
  const [showResultsImmediately, setShowResultsImmediately] = useState(true)
  const [status, setStatus] = useState<QuizStatus>('PUBLISHED')
  const [questions, setQuestions] = useState<QuizQuestionDto[]>(() => [createBlankQuestion(1)])
  const [savingQuiz, setSavingQuiz] = useState(false)

  // Exam Runner & Result state
  const [activeAttempt, setActiveAttempt] = useState<QuizAttemptStartDto | null>(null)
  const [answers, setAnswers] = useState<Record<string, string[]>>({})
  const [secondsLeft, setSecondsLeft] = useState<number | null>(null)
  const [submittingExam, setSubmittingExam] = useState(false)
  const [examResult, setExamResult] = useState<QuizAttemptResultDto | null>(null)
  const autoSubmittedAttemptRef = useRef<string | null>(null)

  // Analytics & Reviews state
  const [selectedQuizId, setSelectedQuizId] = useState<string | null>(null)
  const [analytics, setAnalytics] = useState<QuizAnalyticsDto | null>(null)
  const [reviewSummary, setReviewSummary] = useState<QuizReviewSummaryDto | null>(null)
  const [rating, setRating] = useState('5')
  const [difficulty, setDifficulty] = useState<DifficultyRating>('MEDIUM')
  const [comment, setComment] = useState('')
  const [replyDrafts, setReplyDrafts] = useState<Record<string, string>>({})

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [quizList, attemptList, courseList] = await Promise.all([
        quizApi.getQuizzes(courseFilter || undefined),
        quizApi.getAllMyAttempts().catch(() => []),
        courseApi.getCourses().catch(() => []),
      ])
      setQuizzes(quizList)
      setMyAttempts(attemptList)
      setCourses(courseList)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load quizzes')
    } finally {
      setLoading(false)
    }
  }, [courseFilter])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const handleCourseFilterChange = (nextCourseId: string) => {
    setCourseFilter(nextCourseId)
    if (nextCourseId) {
      setSearchParams({ courseId: nextCourseId })
    } else {
      setSearchParams({})
    }
  }

  const handleSubmitExam = useCallback(async () => {
    if (!activeAttempt) return
    setError(null)
    setSubmittingExam(true)
    try {
      const result = await quizApi.submitAttempt(
        activeAttempt.quizId,
        activeAttempt.attemptId,
        answers,
      )
      setExamResult(result)
      setActiveAttempt(null)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to submit exam')
    } finally {
      setSubmittingExam(false)
    }
  }, [activeAttempt, answers, loadData])

  // Live exam countdown timer with automatic submit at 00:00
  useEffect(() => {
    if (!activeAttempt?.expiresAt) {
      setSecondsLeft(null)
      return
    }
    const updateTimer = () => {
      const diff = Math.max(0, Math.floor((new Date(activeAttempt.expiresAt).getTime() - Date.now()) / 1000))
      setSecondsLeft(diff)
    }
    updateTimer()
    const id = window.setInterval(updateTimer, 1000)
    return () => window.clearInterval(id)
  }, [activeAttempt])

  useEffect(() => {
    if (
      activeAttempt &&
      secondsLeft === 0 &&
      !submittingExam &&
      autoSubmittedAttemptRef.current !== activeAttempt.attemptId
    ) {
      autoSubmittedAttemptRef.current = activeAttempt.attemptId
      void handleSubmitExam()
    }
  }, [activeAttempt, secondsLeft, submittingExam, handleSubmitExam])

  const resetQuizForm = () => {
    setEditingQuizId(null)
    setQuizCourseId(courseFilter)
    setTitle('')
    setDescription('')
    setCategory('General')
    setDurationMinutes('20')
    setPassingPercentage('60')
    setMaxAttempts('3')
    setNegativeFactor('0')
    setShuffleQuestions(false)
    setShuffleOptions(false)
    setShowResultsImmediately(true)
    setStatus('PUBLISHED')
    setQuestions([createBlankQuestion(1)])
  }

  const handleSaveQuiz = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSavingQuiz(true)
    try {
      const payload = {
        courseId: quizCourseId.trim() || undefined,
        title: title.trim(),
        description: description.trim(),
        category: category.trim(),
        status,
        durationMinutes: Number(durationMinutes) || 15,
        passingPercentage: Number(passingPercentage) || 60,
        maxAttempts: Number(maxAttempts) || 0,
        negativeMarkingFactor: Number(negativeFactor) || 0,
        shuffleQuestions,
        shuffleOptions,
        showResultsImmediately,
        questions,
      }
      if (editingQuizId) {
        await quizApi.updateQuiz(editingQuizId, payload)
        setNotice(`Updated quiz "${payload.title}".`)
      } else {
        await quizApi.createQuiz(payload)
        setNotice(`Created quiz "${payload.title}".`)
      }
      resetQuizForm()
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save quiz')
    } finally {
      setSavingQuiz(false)
    }
  }

  const handleEditQuiz = async (quizId: string) => {
    setError(null)
    try {
      const full = await quizApi.getQuizById(quizId)
      setEditingQuizId(full.quizId)
      setQuizCourseId(full.courseId || '')
      setTitle(full.title)
      setDescription(full.description || '')
      setCategory(full.category || 'General')
      setDurationMinutes(String(full.durationMinutes))
      setPassingPercentage(String(full.passingPercentage))
      setMaxAttempts(String(full.maxAttempts))
      setNegativeFactor(String(full.negativeMarkingFactor))
      setShuffleQuestions(Boolean(full.shuffleQuestions))
      setShuffleOptions(Boolean(full.shuffleOptions))
      setShowResultsImmediately(full.showResultsImmediately !== false)
      setStatus(full.status)
      setQuestions(full.questions.length > 0 ? full.questions : [createBlankQuestion(1)])
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load quiz for editing')
    }
  }

  const handleDeleteQuiz = async (quizId: string) => {
    setError(null)
    setNotice(null)
    try {
      await quizApi.deleteQuiz(quizId)
      if (editingQuizId === quizId) resetQuizForm()
      if (selectedQuizId === quizId) {
        setSelectedQuizId(null)
        setReviewSummary(null)
        setAnalytics(null)
      }
      setNotice('Quiz deleted.')
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete quiz')
    }
  }

  const handleToggleStatus = async (quizId: string, nextStatus: QuizStatus) => {
    setError(null)
    try {
      await quizApi.updateQuizStatus(quizId, nextStatus)
      setNotice(`Quiz status updated to ${nextStatus}.`)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to update quiz status')
    }
  }

  // Question Builder helpers
  const updateQuestion = (idx: number, patch: Partial<QuizQuestionDto>) => {
    setQuestions((prev) => prev.map((q, i) => (i === idx ? { ...q, ...patch } : q)))
  }

  const updateOptionText = (qIdx: number, optIdx: number, text: string) => {
    setQuestions((prev) =>
      prev.map((q, i) => {
        if (i !== qIdx) return q
        const nextOpts = q.options.map((o, oi) => (oi === optIdx ? { ...o, text } : o))
        return { ...q, options: nextOpts }
      }),
    )
  }

  const addOption = (qIdx: number) => {
    setQuestions((prev) =>
      prev.map((q, i) =>
        i === qIdx
          ? {
              ...q,
              options: [
                ...q.options,
                { optionId: `opt-${Date.now()}-${q.options.length + 1}`, text: '' },
              ],
            }
          : q,
      ),
    )
  }

  const toggleCorrectOption = (qIdx: number, optionId: string) => {
    setQuestions((prev) =>
      prev.map((q, i) => {
        if (i !== qIdx) return q
        if (q.type === 'SINGLE_CHOICE') {
          return { ...q, correctOptionIds: [optionId] }
        }
        const exists = q.correctOptionIds.includes(optionId)
        const next = exists
          ? q.correctOptionIds.filter((id) => id !== optionId)
          : [...q.correctOptionIds, optionId]
        return { ...q, correctOptionIds: next.length > 0 ? next : [optionId] }
      }),
    )
  }

  // Exam Runner handlers
  const handleStartExam = async (quizId: string) => {
    setError(null)
    setNotice(null)
    setExamResult(null)
    autoSubmittedAttemptRef.current = null
    try {
      const started = await quizApi.startAttempt(quizId)
      setActiveAttempt(started)
      setAnswers(started.savedAnswers || {})
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to start exam')
    }
  }

  const handleSelectAnswer = (questionId: string, optionId: string, type: QuestionType) => {
    setAnswers((prev) => {
      if (type === 'SINGLE_CHOICE') {
        return { ...prev, [questionId]: [optionId] }
      }
      const current = prev[questionId] || []
      const next = current.includes(optionId)
        ? current.filter((id) => id !== optionId)
        : [...current, optionId]
      return { ...prev, [questionId]: next }
    })
  }

  const handleSaveDraft = async () => {
    if (!activeAttempt) return
    setError(null)
    try {
      await quizApi.saveAnswers(activeAttempt.quizId, activeAttempt.attemptId, answers)
      setNotice('Draft answers saved.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save answers')
    }
  }

  // Reviews & Analytics handlers
  const handleInspectQuiz = async (quizId: string) => {
    setSelectedQuizId(quizId)
    setError(null)
    try {
      const rev = await quizApi.getReviews(quizId)
      setReviewSummary(rev)
      if (isTeacher) {
        const stats = await quizApi.getQuizAnalytics(quizId).catch(() => null)
        setAnalytics(stats)
      } else {
        setAnalytics(null)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load quiz feedback')
    }
  }

  const handleSubmitReview = async (e: FormEvent) => {
    e.preventDefault()
    if (!selectedQuizId) return
    setError(null)
    try {
      await quizApi.submitReview(selectedQuizId, {
        rating: Number(rating),
        difficulty,
        comment: comment.trim(),
      })
      setComment('')
      setNotice('Feedback submitted.')
      await handleInspectQuiz(selectedQuizId)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to submit review')
    }
  }

  const handleReplyReview = async (reviewId: string) => {
    if (!selectedQuizId || !replyDrafts[reviewId]?.trim()) return
    setError(null)
    try {
      await quizApi.respondToReview(selectedQuizId, reviewId, {
        teacherResponse: replyDrafts[reviewId].trim(),
      })
      setReplyDrafts((prev) => ({ ...prev, [reviewId]: '' }))
      await handleInspectQuiz(selectedQuizId)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to send response')
    }
  }

  const formatTimer = (secs: number) => {
    const m = Math.floor(secs / 60)
    const s = secs % 60
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }

  const courseNameById = new Map(courses.map((c) => [c.courseId, c.name]))

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">MCQ Assessments &amp; Exams</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">
            Quizzes &amp; Exam Center
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            {isTeacher
              ? 'Create, edit, publish, and analyze timed MCQ exams and respond to student feedback.'
              : 'Take timed MCQ exams, view your score & passing percentage, and share quiz feedback.'}
          </p>
        </div>
        <Button variant="outline" onClick={loadData} disabled={loading}>
          {loading ? 'Refreshing...' : 'Refresh'}
        </Button>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-ink">
          {notice}
        </div>
      )}

      {/* Active Exam Runner */}
      {activeAttempt && (
        <Card className="border-brand/50 space-y-6">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-outline-variant/60 pb-4">
            <div>
              <Badge tone="brand">Attempt #{activeAttempt.attemptNumber} · In Progress</Badge>
              <h2 className="mt-1 font-display text-2xl font-bold text-ink">
                {activeAttempt.quizTitle}
              </h2>
              <p className="text-xs text-ink-muted">
                Total Marks: {activeAttempt.totalMarks} · Passing: {activeAttempt.passingPercentage}%
              </p>
            </div>
            <div className="text-right">
              <p className="text-xs font-semibold text-ink-muted">Time Remaining</p>
              <p className="font-mono text-2xl font-bold text-brand tabular-nums">
                {secondsLeft !== null ? formatTimer(secondsLeft) : `${activeAttempt.durationMinutes}m`}
              </p>
            </div>
          </div>

          <div className="space-y-5">
            {activeAttempt.questions.map((q, idx) => {
              const selected = answers[q.questionId] || []
              return (
                <div
                  key={q.questionId}
                  className="rounded-xl border border-outline-variant/60 bg-surface-low p-4 space-y-3"
                >
                  <div className="flex items-start justify-between gap-3">
                    <p className="font-medium text-ink">
                      {idx + 1}. {q.prompt}
                    </p>
                    <Badge tone="neutral">{q.marks} pts</Badge>
                  </div>
                  <div className="space-y-2">
                    {q.options.map((opt) => {
                      const checked = selected.includes(opt.optionId)
                      return (
                        <label
                          key={opt.optionId}
                          className={`flex items-center gap-3 rounded-lg border px-3.5 py-2.5 text-sm cursor-pointer transition-colors ${
                            checked
                              ? 'border-brand bg-surface-lowest text-ink font-medium'
                              : 'border-outline-variant/40 bg-surface-lowest/60 text-ink-muted hover:text-ink'
                          }`}
                        >
                          <input
                            type={q.type === 'SINGLE_CHOICE' ? 'radio' : 'checkbox'}
                            name={`exam-${q.questionId}`}
                            checked={checked}
                            onChange={() => handleSelectAnswer(q.questionId, opt.optionId, q.type)}
                          />
                          <span>{opt.text}</span>
                        </label>
                      )
                    })}
                  </div>
                </div>
              )
            })}
          </div>

          <div className="flex flex-wrap justify-end gap-3 pt-2">
            <Button type="button" variant="outline" onClick={handleSaveDraft}>
              Save Progress
            </Button>
            <Button type="button" onClick={handleSubmitExam} disabled={submittingExam}>
              {submittingExam ? 'Submitting...' : 'Submit Exam'}
            </Button>
          </div>
        </Card>
      )}

      {/* Exam Result Summary */}
      {examResult && (
        <Card className="space-y-5 border-outline-variant">
          {examResult.resultsVisible === false ? (
            <div className="space-y-2">
              <Badge tone="neutral">Submitted · Results Pending Release</Badge>
              <h2 className="font-display text-2xl font-bold text-ink">
                {examResult.quizTitle} — Attempt Recorded
              </h2>
              <p className="text-sm text-ink-muted">
                Attempt #{examResult.attemptNumber} submitted in {examResult.timeTakenSeconds}s.
                Detailed scores and answers are hidden until your instructor releases results.
              </p>
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-4">
                <div>
                  <Badge tone={examResult.passed ? 'success' : 'error'}>
                    {examResult.passed ? 'PASSED' : 'FAILED'}
                  </Badge>
                  <h2 className="mt-2 font-display text-2xl font-bold text-ink">
                    {examResult.quizTitle} — Result
                  </h2>
                  <p className="text-xs text-ink-muted">
                    Attempt #{examResult.attemptNumber} · Time taken: {examResult.timeTakenSeconds}s
                  </p>
                </div>
                <div className="text-right">
                  <p className="font-display text-4xl font-bold tabular-nums text-ink">
                    {examResult.percentage !== null ? `${examResult.percentage.toFixed(1)}%` : '—'}
                  </p>
                  <p className="font-mono text-xs text-ink-muted">
                    Score: {examResult.earnedMarks ?? '—'} / {examResult.totalMarks ?? '—'}
                  </p>
                </div>
              </div>

              <div className="grid grid-cols-3 gap-4 text-center">
                <div className="rounded-lg bg-surface-low p-3">
                  <p className="text-xs text-ink-muted">Correct</p>
                  <p className="font-display text-xl font-bold text-success">
                    {examResult.correctCount ?? 0}
                  </p>
                </div>
                <div className="rounded-lg bg-surface-low p-3">
                  <p className="text-xs text-ink-muted">Wrong</p>
                  <p className="font-display text-xl font-bold text-danger">
                    {examResult.wrongCount ?? 0}
                  </p>
                </div>
                <div className="rounded-lg bg-surface-low p-3">
                  <p className="text-xs text-ink-muted">Unanswered</p>
                  <p className="font-display text-xl font-bold text-ink">
                    {examResult.unansweredCount ?? 0}
                  </p>
                </div>
              </div>

              {examResult.questionResults?.length > 0 && (
                <div className="space-y-3 pt-2">
                  <h3 className="font-display text-sm font-semibold text-ink">Answer Breakdown</h3>
                  {examResult.questionResults.map((qr, i) => (
                    <div
                      key={qr.questionId}
                      className="rounded-lg border border-outline-variant/50 bg-surface-low p-3.5 text-sm space-y-1"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-medium text-ink">
                          {i + 1}. {qr.prompt}
                        </span>
                        <Badge tone={qr.correct ? 'success' : 'error'}>
                          {qr.correct ? `+${qr.earnedMarks}` : `${qr.earnedMarks}`} / {qr.maxMarks}
                        </Badge>
                      </div>
                      {qr.explanation && (
                        <p className="text-xs text-ink-muted">{qr.explanation}</p>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </>
          )}
        </Card>
      )}

      {/* Quiz Catalog + Teacher Builder */}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card className={isTeacher ? 'lg:col-span-2 space-y-4' : 'lg:col-span-3 space-y-4'}>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <h2 className="font-display text-lg font-semibold text-ink">Available Quizzes</h2>
              <span className="font-mono text-xs text-ink-muted">{quizzes.length} quizzes</span>
            </div>
            <div className="w-56">
              <Select
                label="Filter by Course"
                value={courseFilter}
                onChange={(e) => handleCourseFilterChange(e.target.value)}
              >
                <option value="">All Quizzes</option>
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>
                    {c.name}
                  </option>
                ))}
              </Select>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            {quizzes.map((q) => (
              <div
                key={q.quizId}
                className="rounded-xl border border-outline-variant/60 bg-surface-low p-4 space-y-3"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <h3 className="font-display text-base font-semibold text-ink">{q.title}</h3>
                    <p className="text-xs text-ink-muted mt-0.5">
                      {q.description || 'Timed MCQ assessment'}
                    </p>
                  </div>
                  <Badge tone={q.status === 'PUBLISHED' ? 'success' : 'neutral'}>{q.status}</Badge>
                </div>

                <div className="flex flex-wrap gap-2 font-mono text-[11px] text-ink-muted">
                  <span>{q.questionCount} MCQs</span>
                  <span>·</span>
                  <span>{q.totalMarks} marks</span>
                  <span>·</span>
                  <span>{q.durationMinutes} min</span>
                  <span>·</span>
                  <span>Pass {q.passingPercentage}%</span>
                  {q.courseId && (
                    <>
                      <span>·</span>
                      <span className="text-brand">
                        Course: {courseNameById.get(q.courseId) || q.courseId}
                      </span>
                    </>
                  )}
                </div>

                <div className="flex flex-wrap gap-2 pt-1">
                  {q.status === 'PUBLISHED' && (
                    <Button
                      type="button"
                      className="px-3 py-1 text-xs"
                      onClick={() => handleStartExam(q.quizId)}
                    >
                      Start Exam
                    </Button>
                  )}
                  <Button
                    type="button"
                    variant="outline"
                    className="px-3 py-1 text-xs"
                    onClick={() => handleInspectQuiz(q.quizId)}
                  >
                    Reviews {isTeacher ? '& Stats' : ''}
                  </Button>
                  {isTeacher && (
                    <>
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs"
                        onClick={() => handleEditQuiz(q.quizId)}
                      >
                        Edit
                      </Button>
                      {q.status !== 'PUBLISHED' && (
                        <Button
                          type="button"
                          variant="ghost"
                          className="px-2.5 py-1 text-xs"
                          onClick={() => handleToggleStatus(q.quizId, 'PUBLISHED')}
                        >
                          Publish
                        </Button>
                      )}
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs text-danger"
                        onClick={() => handleDeleteQuiz(q.quizId)}
                      >
                        Delete
                      </Button>
                    </>
                  )}
                </div>
              </div>
            ))}
            {!loading && quizzes.length === 0 && (
              <p className="text-sm text-ink-muted col-span-2 py-6 text-center">
                No quizzes available yet.
              </p>
            )}
          </div>
        </Card>

        {/* Teacher-Only Quiz Builder */}
        {isTeacher && (
          <Card>
            <h2 className="font-display text-lg font-semibold text-ink">
              {editingQuizId ? 'Edit Quiz' : 'Create MCQ Quiz'}
            </h2>
            <p className="mt-1 text-xs text-ink-muted">
              Only teachers can create, modify, or delete quizzes.
            </p>
            <form onSubmit={handleSaveQuiz} className="mt-5 space-y-4">
              <Input
                label="Quiz Title"
                placeholder="e.g. Algorithms Midterm"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                required
              />
              <Input
                label="Description"
                placeholder="Covers sorting, graphs, and DP"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
              />
              <Select
                label="Linked Course"
                value={quizCourseId}
                onChange={(e) => setQuizCourseId(e.target.value)}
              >
                <option value="">Standalone Quiz (No Course)</option>
                {courses.map((c) => (
                  <option key={c.courseId} value={c.courseId}>
                    {c.name}
                  </option>
                ))}
              </Select>
              <div className="grid grid-cols-2 gap-3">
                <Input
                  label="Duration (min)"
                  type="number"
                  min="1"
                  value={durationMinutes}
                  onChange={(e) => setDurationMinutes(e.target.value)}
                  required
                />
                <Input
                  label="Passing %"
                  type="number"
                  min="0"
                  max="100"
                  value={passingPercentage}
                  onChange={(e) => setPassingPercentage(e.target.value)}
                  required
                />
              </div>
              <div className="grid grid-cols-3 gap-3">
                <Input
                  label="Max Attempts"
                  type="number"
                  min="0"
                  value={maxAttempts}
                  onChange={(e) => setMaxAttempts(e.target.value)}
                />
                <Input
                  label="Negative Marking"
                  type="number"
                  step="0.05"
                  min="0"
                  max="1"
                  value={negativeFactor}
                  onChange={(e) => setNegativeFactor(e.target.value)}
                />
                <Select
                  label="Status"
                  value={status}
                  onChange={(e) => setStatus(e.target.value as QuizStatus)}
                >
                  <option value="PUBLISHED">PUBLISHED</option>
                  <option value="DRAFT">DRAFT</option>
                  <option value="ARCHIVED">ARCHIVED</option>
                </Select>
              </div>

              <div className="space-y-2 rounded-lg border border-outline-variant/60 bg-surface-low p-3 text-xs">
                <label className="flex items-center gap-2 cursor-pointer text-ink">
                  <input
                    type="checkbox"
                    checked={shuffleQuestions}
                    onChange={(e) => setShuffleQuestions(e.target.checked)}
                  />
                  <span>Shuffle Questions</span>
                </label>
                <label className="flex items-center gap-2 cursor-pointer text-ink">
                  <input
                    type="checkbox"
                    checked={shuffleOptions}
                    onChange={(e) => setShuffleOptions(e.target.checked)}
                  />
                  <span>Shuffle Options</span>
                </label>
                <label className="flex items-center gap-2 cursor-pointer text-ink">
                  <input
                    type="checkbox"
                    checked={showResultsImmediately}
                    onChange={(e) => setShowResultsImmediately(e.target.checked)}
                  />
                  <span>Show Results Immediately</span>
                </label>
              </div>

              <div className="space-y-3 border-t border-outline-variant/60 pt-3">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-semibold text-ink">
                    Questions ({questions.length})
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    className="px-2.5 py-1 text-xs"
                    onClick={() =>
                      setQuestions((prev) => [...prev, createBlankQuestion(prev.length + 1)])
                    }
                  >
                    + Add Question
                  </Button>
                </div>

                {questions.map((q, qIdx) => (
                  <div
                    key={q.questionId}
                    className="rounded-lg border border-outline-variant/60 bg-surface-low p-3 space-y-2.5"
                  >
                    <Input
                      label={`Question ${qIdx + 1} Prompt`}
                      placeholder="Enter MCQ question"
                      value={q.prompt}
                      onChange={(e) => updateQuestion(qIdx, { prompt: e.target.value })}
                      required
                    />
                    <div className="grid grid-cols-2 gap-2">
                      <Select
                        label="Type"
                        value={q.type}
                        onChange={(e) =>
                          updateQuestion(qIdx, {
                            type: e.target.value as QuestionType,
                            correctOptionIds: [q.options[0]?.optionId].filter(Boolean),
                          })
                        }
                      >
                        <option value="SINGLE_CHOICE">Single Choice</option>
                        <option value="MULTI_SELECT">Multi Select</option>
                      </Select>
                      <Input
                        label="Marks"
                        type="number"
                        min="1"
                        value={String(q.marks)}
                        onChange={(e) =>
                          updateQuestion(qIdx, { marks: Math.max(1, Number(e.target.value) || 1) })
                        }
                      />
                    </div>

                    <div className="space-y-1.5">
                      <span className="text-[11px] font-semibold text-ink-muted">
                        Options (select correct answer)
                      </span>
                      {q.options.map((opt, oIdx) => (
                        <div key={opt.optionId} className="flex items-center gap-2">
                          <input
                            type={q.type === 'SINGLE_CHOICE' ? 'radio' : 'checkbox'}
                            name={`correct-${q.questionId}`}
                            checked={q.correctOptionIds.includes(opt.optionId)}
                            onChange={() => toggleCorrectOption(qIdx, opt.optionId)}
                            aria-label={`Mark option ${oIdx + 1} correct`}
                          />
                          <input
                            type="text"
                            placeholder={`Option ${oIdx + 1}`}
                            value={opt.text}
                            onChange={(e) => updateOptionText(qIdx, oIdx, e.target.value)}
                            required
                            className="flex-1 rounded-md border border-outline-variant bg-surface-lowest px-2.5 py-1 text-xs text-ink"
                          />
                        </div>
                      ))}
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2 py-0.5 text-[11px]"
                        onClick={() => addOption(qIdx)}
                      >
                        + Add Option
                      </Button>
                    </div>
                  </div>
                ))}
              </div>

              <div className="flex gap-2">
                <Button type="submit" className="flex-1" disabled={savingQuiz}>
                  {savingQuiz ? 'Saving...' : editingQuizId ? 'Update Quiz' : 'Create Quiz'}
                </Button>
                {editingQuizId && (
                  <Button type="button" variant="outline" onClick={resetQuizForm}>
                    Cancel
                  </Button>
                )}
              </div>
            </form>
          </Card>
        )}
      </div>

      {/* Reviews, Feedback & Teacher Analytics */}
      {selectedQuizId && reviewSummary && (
        <div className="grid gap-6 lg:grid-cols-3">
          <Card className="lg:col-span-2 space-y-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="font-display text-lg font-semibold text-ink">
                  Quiz Reviews &amp; Feedback
                </h2>
                <p className="text-xs text-ink-muted">
                  Average Rating: {reviewSummary.averageRating.toFixed(1)} / 5 ({reviewSummary.totalReviews}{' '}
                  reviews)
                </p>
              </div>
              {analytics && (
                <div className="flex flex-wrap gap-2 font-mono text-xs">
                  <Badge tone="brand">Attempts: {analytics.totalAttempts}</Badge>
                  <Badge tone="success">Pass Rate: {analytics.passRatePercentage}%</Badge>
                  <Badge tone="neutral">Avg: {analytics.averagePercentage}%</Badge>
                </div>
              )}
            </div>

            <div className="space-y-3">
              {reviewSummary.reviews.map((rev) => (
                <div
                  key={rev.reviewId}
                  className="rounded-xl border border-outline-variant/60 bg-surface-low p-4 space-y-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-sm text-ink">{rev.username}</span>
                    <div className="flex items-center gap-2">
                      <Badge tone="neutral">{rev.difficulty}</Badge>
                      <Badge tone="brand">{rev.rating} / 5</Badge>
                    </div>
                  </div>
                  <p className="text-sm text-ink">{rev.comment}</p>
                  {rev.teacherResponse && (
                    <div className="rounded-lg bg-surface-lowest p-3 border border-outline-variant/50 text-xs">
                      <span className="font-semibold text-brand">
                        Teacher Reply ({rev.respondedByUsername}):{' '}
                      </span>
                      <span className="text-ink">{rev.teacherResponse}</span>
                    </div>
                  )}
                  {isTeacher && !rev.teacherResponse && (
                    <div className="flex gap-2 pt-1">
                      <input
                        type="text"
                        placeholder="Reply to student feedback..."
                        value={replyDrafts[rev.reviewId] || ''}
                        onChange={(e) =>
                          setReplyDrafts((prev) => ({ ...prev, [rev.reviewId]: e.target.value }))
                        }
                        className="flex-1 rounded-lg border border-outline-variant bg-surface-lowest px-3 py-1.5 text-xs text-ink"
                      />
                      <Button
                        type="button"
                        variant="outline"
                        className="px-3 py-1 text-xs"
                        onClick={() => handleReplyReview(rev.reviewId)}
                      >
                        Reply
                      </Button>
                    </div>
                  )}
                </div>
              ))}
              {reviewSummary.reviews.length === 0 && (
                <p className="text-sm text-ink-muted">No feedback submitted yet.</p>
              )}
            </div>
          </Card>

          <Card>
            <h2 className="font-display text-lg font-semibold text-ink">Leave Feedback</h2>
            <p className="mt-1 text-xs text-ink-muted">
              Rate this quiz and help teachers improve exam quality.
            </p>
            <form onSubmit={handleSubmitReview} className="mt-5 space-y-4">
              <Select
                label="Rating (1-5)"
                value={rating}
                onChange={(e) => setRating(e.target.value)}
              >
                <option value="5">5 — Excellent</option>
                <option value="4">4 — Good</option>
                <option value="3">3 — Average</option>
                <option value="2">2 — Needs Work</option>
                <option value="1">1 — Poor</option>
              </Select>
              <Select
                label="Difficulty"
                value={difficulty}
                onChange={(e) => setDifficulty(e.target.value as DifficultyRating)}
              >
                <option value="EASY">EASY</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HARD">HARD</option>
              </Select>
              <Input
                label="Comment"
                placeholder="Share your experience..."
                value={comment}
                onChange={(e) => setComment(e.target.value)}
                required
              />
              <Button type="submit" className="w-full">
                Submit Feedback
              </Button>
            </form>
          </Card>
        </div>
      )}

      {/* Past Attempts History */}
      {myAttempts.length > 0 && (
        <Card className="overflow-hidden p-0">
          <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
            <h2 className="font-display text-lg font-semibold text-ink">My Exam History</h2>
            <span className="font-mono text-xs text-ink-muted">{myAttempts.length} attempts</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
                <tr>
                  <th className="px-6 py-3">Quiz</th>
                  <th className="px-6 py-3">Attempt</th>
                  <th className="px-6 py-3">Score</th>
                  <th className="px-6 py-3">Percentage</th>
                  <th className="px-6 py-3">Result</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/40">
                {myAttempts.map((a) => (
                  <tr key={a.attemptId} className="hover:bg-surface-low/50 transition-colors">
                    <td className="px-6 py-3.5 font-medium text-ink">{a.quizTitle}</td>
                    <td className="px-6 py-3.5 font-mono text-xs">#{a.attemptNumber}</td>
                    <td className="px-6 py-3.5 font-mono text-xs">
                      {a.resultsVisible === false
                        ? 'Hidden'
                        : `${a.earnedMarks ?? '—'} / ${a.totalMarks ?? '—'}`}
                    </td>
                    <td className="px-6 py-3.5 font-mono text-xs font-semibold">
                      {a.resultsVisible === false || a.percentage === null
                        ? 'Pending Release'
                        : `${a.percentage.toFixed(1)}%`}
                    </td>
                    <td className="px-6 py-3.5">
                      {a.resultsVisible === false ? (
                        <Badge tone="neutral">PENDING</Badge>
                      ) : (
                        <Badge tone={a.passed ? 'success' : 'error'}>
                          {a.passed ? 'PASSED' : 'FAILED'}
                        </Badge>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  )
}
