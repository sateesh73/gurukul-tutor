import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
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
    render(<CoursesPage />)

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
    render(<CoursesPage />)

    expect(await screen.findByText('Calculus 101')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Create Course' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /open curriculum/i }))
    await user.click(screen.getByRole('button', { name: /mark complete/i }))

    await waitFor(() => {
      expect(completeSpy).toHaveBeenCalledWith('c1', 'l1')
    })
    expect(await screen.findByText('Certificate: CERT-123')).toBeInTheDocument()
  })
})
