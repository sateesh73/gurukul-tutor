import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { courseApi } from '../course/courseApi'
import { notesApi } from '../resource/notesApi'
import { attendanceApi } from './attendanceApi'
import { AttendancePage } from './AttendancePage'

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    user: { userId: 5, username: 'ananya_teacher', companyId: 1, accessLevel: 3 },
  }),
}))

describe('AttendancePage', () => {
  it('allows teacher to mark attendance, view monthly marks, and schedule calendar event with linked note', async () => {
    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([
      {
        courseId: 'c1',
        companyId: 1,
        name: 'Java Fundamentals',
        description: 'Core Java',
        price: 49,
        subscriptionPackage: 'GOLD',
        status: 'PUBLISHED',
        modules: [],
      },
    ])
    vi.spyOn(attendanceApi, 'getRoster').mockResolvedValue([
      {
        rosterId: 'r1',
        companyId: 1,
        courseId: 'c1',
        courseTitle: 'Java Fundamentals',
        studentUserId: 's1',
        studentUsername: 'aarav_student',
        enrolledVia: 'COURSE',
        enrolledAt: '2026-12-01T00:00:00Z',
      },
    ])
    vi.spyOn(attendanceApi, 'getRecordsByDate').mockResolvedValue([])
    const markSpy = vi.spyOn(attendanceApi, 'markAttendance').mockResolvedValue([])
    vi.spyOn(attendanceApi, 'getMonthlySummary').mockResolvedValue([
      {
        courseId: 'c1',
        courseTitle: 'Java Fundamentals',
        year: 2026,
        month: 12,
        studentUserId: 's1',
        studentUsername: 'aarav_student',
        totalSessions: 4,
        presentCount: 3,
        lateCount: 0,
        absentCount: 1,
        excusedCount: 0,
        attendancePercentage: 75,
        maxMarks: 10,
        suggestedMarks: 7.5,
      },
    ])
    vi.spyOn(attendanceApi, 'getCalendarEvents').mockResolvedValue([])
    const createEventSpy = vi.spyOn(attendanceApi, 'createCalendarEvent').mockResolvedValue({
      eventId: 'e1',
      companyId: 1,
      userId: '5',
      title: 'Spring Boot Live',
      eventDate: '2026-12-04',
      startTime: '09:00',
      endTime: '10:00',
      eventType: 'CLASS',
      mode: 'ONLINE',
      linkedNoteId: 'n1',
      linkedNotePath: 'Java Fundamentals/2026-12-04-spring-boot-live.md',
    })
    vi.spyOn(notesApi, 'getNoteById').mockResolvedValue({
      noteId: 'n1',
      companyId: 1,
      userId: '5',
      fullPath: 'Java Fundamentals/2026-12-04-spring-boot-live.md',
      folderPath: 'Java Fundamentals',
      fileName: '2026-12-04-spring-boot-live.md',
      content: '<h2>Spring Boot Live</h2>',
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <AttendancePage />
      </MemoryRouter>,
    )

    // 1. Register tab
    expect(await screen.findByText('aarav_student')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /save register/i }))
    await waitFor(() => expect(markSpy).toHaveBeenCalled())

    // 2. Monthly Report & Marks tab
    await user.click(screen.getByRole('button', { name: /monthly report & marks/i }))
    expect(await screen.findByText('7.5 / 10')).toBeInTheDocument()

    // 3. Calendar & Notes tab
    await user.click(screen.getByRole('button', { name: /calendar & notes/i }))
    await user.type(screen.getByLabelText(/title/i), 'Spring Boot Live')
    await user.click(screen.getByRole('button', { name: /add to calendar/i }))

    await waitFor(() => expect(createEventSpy).toHaveBeenCalled())
    expect(await screen.findByDisplayValue('2026-12-04-spring-boot-live.md')).toBeInTheDocument()
  })
})
