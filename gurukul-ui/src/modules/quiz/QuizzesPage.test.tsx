import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { courseApi } from '../course/courseApi'
import { quizApi } from './quizApi'
import { QuizzesPage } from './QuizzesPage'

const mockUseAuth = vi.fn()

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

describe('QuizzesPage', () => {
  it('shows Create MCQ Quiz builder and Edit/Delete actions for Teacher', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 5,
        username: 'ananya_teacher',
        companyId: 2,
        access: 'TEACHER',
        accessLevel: 3,
        roles: ['TEACHER'],
      },
    })

    const getQuizzesSpy = vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([
      {
        quizId: 'q1',
        companyId: 2,
        courseId: 'c1',
        createdByUsername: 'ananya_teacher',
        title: 'Algorithms Midterm',
        description: 'Graphs and DP',
        status: 'PUBLISHED',
        durationMinutes: 30,
        passingPercentage: 60,
        maxAttempts: 2,
        totalMarks: 10,
        questionCount: 2,
      },
    ])
    vi.spyOn(quizApi, 'getAllMyAttempts').mockResolvedValue([])
    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([
      {
        courseId: 'c1',
        companyId: 2,
        name: 'Calculus 101',
        price: 49,
        subscriptionPackage: 'GOLD',
        status: 'PUBLISHED',
        modules: [],
      },
    ])
    const createSpy = vi.spyOn(quizApi, 'createQuiz').mockResolvedValue({
      quizId: 'q2',
      companyId: 2,
      courseId: 'c1',
      createdByUserId: '5',
      createdByUsername: 'ananya_teacher',
      title: 'Java Basics',
      status: 'PUBLISHED',
      durationMinutes: 20,
      passingPercentage: 60,
      maxAttempts: 3,
      negativeMarkingFactor: 0.25,
      shuffleQuestions: true,
      shuffleOptions: true,
      showResultsImmediately: false,
      totalMarks: 5,
      questionCount: 1,
      questions: [],
    })
    const deleteSpy = vi.spyOn(quizApi, 'deleteQuiz').mockResolvedValue(undefined)

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <QuizzesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Algorithms Midterm')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Create MCQ Quiz' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Edit' })).toBeInTheDocument()

    await user.click(screen.getByLabelText(/filter by course/i))
    await user.click(await screen.findByRole('option', { name: /Calculus 101/i }))
    await waitFor(() => {
      expect(getQuizzesSpy).toHaveBeenCalledWith('c1')
    })

    await user.type(screen.getByLabelText(/quiz title/i), 'Java Basics')
    await user.click(screen.getByLabelText(/linked course/i))
    await user.click(await screen.findByRole('option', { name: /Calculus 101/i }))
    const negInput = screen.getByLabelText(/negative marking/i)
    await user.clear(negInput)
    await user.type(negInput, '0.25')
    await user.click(screen.getByLabelText(/shuffle questions/i))
    await user.click(screen.getByLabelText(/shuffle options/i))
    await user.click(screen.getByLabelText(/show results immediately/i))
    await user.type(screen.getByLabelText(/question 1 prompt/i), 'What is JVM?')
    await user.type(screen.getByPlaceholderText('Option 1'), 'Java Virtual Machine')
    await user.type(screen.getByPlaceholderText('Option 2'), 'Java Variable Method')
    await user.click(screen.getByRole('button', { name: /create quiz/i }))

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          courseId: 'c1',
          title: 'Java Basics',
          negativeMarkingFactor: 0.25,
          shuffleQuestions: true,
          shuffleOptions: true,
          showResultsImmediately: false,
        }),
      )
    })

    await user.click(screen.getByRole('button', { name: 'Delete' }))
    await waitFor(() => {
      expect(deleteSpy).toHaveBeenCalledWith('q1')
    })
  })

  it('hides teacher authoring controls for Student and runs timed exam + shows PASSED percentage', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 9,
        username: 'aarav_student',
        companyId: 2,
        access: 'STUDENT',
        accessLevel: 4,
        roles: ['STUDENT'],
      },
    })

    vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([
      {
        quizId: 'q1',
        companyId: 2,
        createdByUsername: 'ananya_teacher',
        title: 'Algorithms Midterm',
        description: 'Graphs and DP',
        status: 'PUBLISHED',
        durationMinutes: 30,
        passingPercentage: 60,
        maxAttempts: 2,
        totalMarks: 10,
        questionCount: 1,
      },
    ])
    vi.spyOn(quizApi, 'getAllMyAttempts').mockResolvedValue([])
    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([])
    vi.spyOn(quizApi, 'startAttempt').mockResolvedValue({
      attemptId: 'att-1',
      quizId: 'q1',
      quizTitle: 'Algorithms Midterm',
      attemptNumber: 1,
      durationMinutes: 30,
      totalMarks: 10,
      passingPercentage: 60,
      startedAt: new Date().toISOString(),
      expiresAt: new Date(Date.now() + 30 * 60_000).toISOString(),
      questions: [
        {
          questionId: 'ques-1',
          prompt: 'Time complexity of binary search?',
          type: 'SINGLE_CHOICE',
          options: [
            { optionId: 'o1', text: 'O(log n)' },
            { optionId: 'o2', text: 'O(n^2)' },
          ],
          correctOptionIds: [],
          marks: 10,
        },
      ],
      savedAnswers: {},
    })
    const submitSpy = vi.spyOn(quizApi, 'submitAttempt').mockResolvedValue({
      attemptId: 'att-1',
      quizId: 'q1',
      quizTitle: 'Algorithms Midterm',
      userId: '9',
      username: 'aarav_student',
      attemptNumber: 1,
      status: 'SUBMITTED',
      resultsVisible: true,
      earnedMarks: 10,
      totalMarks: 10,
      percentage: 100,
      passed: true,
      correctCount: 1,
      wrongCount: 0,
      unansweredCount: 0,
      timeTakenSeconds: 45,
      startedAt: new Date().toISOString(),
      submittedAt: new Date().toISOString(),
      questionResults: [
        {
          questionId: 'ques-1',
          prompt: 'Time complexity of binary search?',
          selectedOptionIds: ['o1'],
          correctOptionIds: ['o1'],
          correct: true,
          earnedMarks: 10,
          maxMarks: 10,
          explanation: 'Binary search halves the search space each step.',
        },
      ],
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <QuizzesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Algorithms Midterm')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Create MCQ Quiz' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /start exam/i }))
    expect(await screen.findByText(/Time complexity of binary search\?/)).toBeInTheDocument()

    await user.click(screen.getByLabelText('O(log n)'))
    await user.click(screen.getByRole('button', { name: /submit exam/i }))

    await waitFor(() => {
      expect(submitSpy).toHaveBeenCalledWith('q1', 'att-1', { 'ques-1': ['o1'] })
    })
    expect(await screen.findByText('PASSED')).toBeInTheDocument()
    expect(screen.getByText('100.0%')).toBeInTheDocument()
  })

  it('hides scores when resultsVisible is false and auto-submits when countdown hits 00:00', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 9,
        username: 'aarav_student',
        companyId: 2,
        access: 'STUDENT',
        accessLevel: 4,
        roles: ['STUDENT'],
      },
    })

    vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([
      {
        quizId: 'q1',
        companyId: 2,
        courseId: 'c1',
        createdByUsername: 'ananya_teacher',
        title: 'Closed Book Final',
        status: 'PUBLISHED',
        durationMinutes: 15,
        passingPercentage: 60,
        maxAttempts: 1,
        totalMarks: 10,
        questionCount: 1,
      },
    ])
    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([])
    vi.spyOn(quizApi, 'getAllMyAttempts').mockResolvedValue([
      {
        attemptId: 'att-prev',
        quizId: 'q1',
        quizTitle: 'Closed Book Final',
        userId: '9',
        username: 'aarav_student',
        attemptNumber: 1,
        status: 'SUBMITTED',
        resultsVisible: false,
        earnedMarks: null,
        totalMarks: null,
        percentage: null,
        passed: null,
        correctCount: null,
        wrongCount: null,
        unansweredCount: null,
        timeTakenSeconds: 120,
        startedAt: new Date().toISOString(),
        submittedAt: new Date().toISOString(),
        questionResults: [],
      },
    ])
    vi.spyOn(quizApi, 'startAttempt').mockResolvedValue({
      attemptId: 'att-exp',
      quizId: 'q1',
      quizTitle: 'Closed Book Final',
      attemptNumber: 2,
      durationMinutes: 15,
      totalMarks: 10,
      passingPercentage: 60,
      startedAt: new Date(Date.now() - 20 * 60_000).toISOString(),
      expiresAt: new Date(Date.now() - 1000).toISOString(),
      questions: [
        {
          questionId: 'ques-1',
          prompt: 'Expired question?',
          type: 'SINGLE_CHOICE',
          options: [{ optionId: 'o1', text: 'Yes' }],
          correctOptionIds: [],
          marks: 10,
        },
      ],
      savedAnswers: {},
    })
    const submitSpy = vi.spyOn(quizApi, 'submitAttempt').mockResolvedValue({
      attemptId: 'att-exp',
      quizId: 'q1',
      quizTitle: 'Closed Book Final',
      userId: '9',
      username: 'aarav_student',
      attemptNumber: 2,
      status: 'SUBMITTED',
      resultsVisible: false,
      earnedMarks: null,
      totalMarks: null,
      percentage: null,
      passed: null,
      correctCount: null,
      wrongCount: null,
      unansweredCount: null,
      timeTakenSeconds: 900,
      startedAt: new Date().toISOString(),
      submittedAt: new Date().toISOString(),
      questionResults: [],
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter initialEntries={['/quizzes?courseId=c1']}>
        <QuizzesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Pending Release')).toBeInTheDocument()
    expect(screen.getByText('PENDING')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /start exam/i }))

    await waitFor(() => {
      expect(submitSpy).toHaveBeenCalledWith('q1', 'att-exp', {})
    })
    expect(await screen.findByText('Submitted · Results Pending Release')).toBeInTheDocument()
    expect(
      screen.getByText(/Detailed scores and answers are hidden until your instructor releases results/i),
    ).toBeInTheDocument()
    expect(screen.queryByText('PASSED')).not.toBeInTheDocument()
  })
})
