import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { quizApi } from '../quiz/quizApi'
import { courseApi } from './courseApi'
import { CoursesPage } from './CoursesPage'

const mockUseAuth = vi.fn()

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

describe('CoursesPage', () => {
  it('allows staff to create a course and add a lesson', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 5,
        username: 'teacher1',
        companyId: 2,
        accessLevel: 3,
        isGurukulAdmin: false,
        isCompanyAdmin: false,
      },
    })

    const courseObj = {
      courseId: 'c1',
      companyId: 2,
      name: 'Calculus 101',
      description: 'Limits and derivatives',
      price: 49,
      subscriptionPackage: 'GOLD' as const,
      status: 'PUBLISHED' as const,
      modules: [
        {
          moduleId: 'm1',
          title: 'Module 1: Foundations',
          orderIndex: 1,
          lessons: [],
        },
      ],
    }

    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([courseObj])
    vi.spyOn(courseApi, 'getMyProgress').mockResolvedValue([])
    vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([])
    const createSpy = vi.spyOn(courseApi, 'createCourse').mockResolvedValue(courseObj)
    const addLessonSpy = vi.spyOn(courseApi, 'addLesson').mockResolvedValue({
      lessonId: 'l1',
      title: 'Limits Intro',
      type: 'TEXT',
      durationMinutes: 15,
      preview: false,
      textContent: 'Definition of limits',
    })
    vi.spyOn(courseApi, 'getCourseById').mockResolvedValue({
      ...courseObj,
      modules: [
        {
          ...courseObj.modules[0],
          lessons: [
            {
              lessonId: 'l1',
              title: 'Limits Intro',
              type: 'TEXT',
              durationMinutes: 15,
              preview: false,
            },
          ],
        },
      ],
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <CoursesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Calculus 101')).toBeInTheDocument()

    // Create a new course
    await user.type(screen.getByLabelText(/course title/i), 'Linear Algebra')
    await user.click(screen.getByRole('button', { name: /create course/i }))

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalled()
    })

    // Add a lesson to the selected course
    await user.type(screen.getByLabelText(/lesson title/i), 'Limits Intro')
    await user.type(screen.getByLabelText(/text content/i), 'Definition of limits')
    await user.click(screen.getByRole('button', { name: /add lesson/i }))

    await waitFor(() => {
      expect(addLessonSpy).toHaveBeenCalledWith('c1', 'm1', {
        title: 'Limits Intro',
        type: 'TEXT',
        durationMinutes: 15,
        preview: false,
        textContent: 'Definition of limits',
      })
    })
  })

  it('hides Create Course form for students and supports completing a lesson', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 9,
        username: 'student1',
        companyId: 2,
        accessLevel: 4,
        isGurukulAdmin: false,
        isCompanyAdmin: false,
      },
    })

    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([
      {
        courseId: 'c1',
        companyId: 2,
        name: 'Calculus 101',
        price: 49,
        subscriptionPackage: 'GOLD',
        status: 'PUBLISHED',
        modules: [
          {
            moduleId: 'm1',
            title: 'Module 1',
            orderIndex: 1,
            lessons: [
              {
                lessonId: 'l1',
                title: 'Lesson 1',
                type: 'TEXT',
                durationMinutes: 10,
                preview: true,
              },
            ],
          },
        ],
      },
    ])
    vi.spyOn(courseApi, 'getMyProgress').mockResolvedValue([])
    vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([])
    const completeSpy = vi.spyOn(courseApi, 'completeLesson').mockResolvedValue({
      progressId: 'p1',
      userId: '9',
      companyId: 2,
      courseId: 'c1',
      completedLessonIds: ['l1'],
      totalLessons: 1,
      progressPercent: 100,
      completed: true,
      certificateId: 'CERT-123',
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <CoursesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Calculus 101')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Create Course' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /open curriculum/i }))
    await user.click(screen.getByRole('button', { name: /mark complete/i }))

    await waitFor(() => {
      expect(completeSpy).toHaveBeenCalledWith('c1', 'l1')
    })
    expect(await screen.findByText('Certificate: CERT-123')).toBeInTheDocument()
  })

  it('renders HTML5 video player for VIDEO lessons and displays Course Quizzes with Passed badge and link', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 9,
        username: 'student1',
        companyId: 2,
        accessLevel: 4,
        isGurukulAdmin: false,
        isCompanyAdmin: false,
      },
    })

    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([
      {
        courseId: 'c1',
        companyId: 2,
        name: 'Calculus 101',
        price: 49,
        subscriptionPackage: 'GOLD',
        status: 'PUBLISHED',
        modules: [
          {
            moduleId: 'm1',
            title: 'Module 1',
            orderIndex: 1,
            lessons: [
              {
                lessonId: 'v1',
                title: 'Video Lecture 1',
                type: 'VIDEO',
                durationMinutes: 12,
                preview: true,
              },
            ],
          },
        ],
      },
    ])
    vi.spyOn(courseApi, 'getMyProgress').mockResolvedValue([
      {
        progressId: 'p1',
        userId: '9',
        companyId: 2,
        courseId: 'c1',
        completedLessonIds: [],
        passedQuizIds: ['q1'],
        totalLessons: 1,
        progressPercent: 0,
        completed: false,
      },
    ])
    vi.spyOn(quizApi, 'getQuizzes').mockResolvedValue([
      {
        quizId: 'q1',
        companyId: 2,
        courseId: 'c1',
        createdByUsername: 'teacher1',
        title: 'Limits Checkpoint Quiz',
        status: 'PUBLISHED',
        durationMinutes: 15,
        passingPercentage: 60,
        maxAttempts: 2,
        totalMarks: 10,
        questionCount: 5,
      },
    ])
    vi.spyOn(courseApi, 'getLessonContent').mockResolvedValue({
      courseId: 'c1',
      lessonId: 'v1',
      title: 'Video Lecture 1',
      type: 'VIDEO',
      preview: true,
      accessUrl: '/media/2/c1/v1.mp4?expires=9999999999&sig=signed123',
      expiresAt: new Date(Date.now() + 3600_000).toISOString(),
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <CoursesPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('Calculus 101')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /open curriculum/i }))

    expect(await screen.findByText('Course Quizzes')).toBeInTheDocument()
    expect(await screen.findByText('Limits Checkpoint Quiz')).toBeInTheDocument()
    expect(screen.getByText('Passed')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /open course quizzes/i })).toHaveAttribute(
      'href',
      '/quizzes?courseId=c1',
    )

    await user.click(screen.getByRole('button', { name: 'View' }))
    await waitFor(() => {
      const videoEl = document.querySelector('video')
      expect(videoEl).not.toBeNull()
      expect(videoEl?.hasAttribute('controls')).toBe(true)
      expect(videoEl?.getAttribute('src')).toBe(
        '/media/2/c1/v1.mp4?expires=9999999999&sig=signed123',
      )
    })
  })
})
