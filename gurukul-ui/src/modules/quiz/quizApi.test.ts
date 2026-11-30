import { describe, expect, it, vi } from 'vitest'
import { apiClient } from '../../shared/api/apiClient'
import { quizApi } from './quizApi'

describe('quizApi', () => {
  it('calls quiz CRUD endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue([])
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({})
    const patchSpy = vi.spyOn(apiClient, 'patch').mockResolvedValue({})
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue(undefined)

    await quizApi.getQuizzes()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/quizzes')

    await quizApi.getQuizzes('c1')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/quizzes?courseId=c1')

    await quizApi.getQuizById('q1')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1')

    const req = {
      title: 'Java MCQ',
      durationMinutes: 20,
      passingPercentage: 60,
      maxAttempts: 2,
      negativeMarkingFactor: 0,
      shuffleQuestions: false,
      shuffleOptions: false,
      showResultsImmediately: true,
      questions: [],
    }
    await quizApi.createQuiz(req)
    expect(postSpy).toHaveBeenCalledWith('/api/v1/quizzes', req)

    await quizApi.updateQuiz('q1', req)
    expect(putSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1', req)

    await quizApi.updateQuizStatus('q1', 'PUBLISHED')
    expect(patchSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/status?status=PUBLISHED')

    await quizApi.deleteQuiz('q1')
    expect(delSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1')
  })

  it('calls attempt, scoring, analytics, and review endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({})
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({})
    const patchSpy = vi.spyOn(apiClient, 'patch').mockResolvedValue({})

    await quizApi.startAttempt('q1')
    expect(postSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/attempts/start')

    await quizApi.saveAnswers('q1', 'att1', { ques1: ['o1'] })
    expect(putSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/attempts/att1/answers', {
      answers: { ques1: ['o1'] },
    })

    await quizApi.submitAttempt('q1', 'att1', { ques1: ['o1'] })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/attempts/att1/submit', {
      answers: { ques1: ['o1'] },
    })

    await quizApi.getAllMyAttempts()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/quizzes/attempts/me')

    await quizApi.getQuizAnalytics('q1')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/analytics')

    await quizApi.submitReview('q1', { rating: 5, difficulty: 'MEDIUM', comment: 'Great!' })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/reviews', {
      rating: 5,
      difficulty: 'MEDIUM',
      comment: 'Great!',
    })

    await quizApi.respondToReview('q1', 'rev1', { teacherResponse: 'Thanks!' })
    expect(patchSpy).toHaveBeenCalledWith('/api/v1/quizzes/q1/reviews/rev1/response', {
      teacherResponse: 'Thanks!',
    })
  })
})
