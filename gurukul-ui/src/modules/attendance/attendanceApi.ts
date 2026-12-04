import { apiClient } from '../../shared/api/apiClient'
import type {
  AttendanceRecordDto,
  CalendarEventDto,
  CourseRosterDto,
  CreateDoubtSlotRequest,
  DoubtSlotDto,
  MarkAttendanceRequest,
  MonthlyAttendanceSummaryDto,
  UpsertCalendarEventRequest,
} from './types'

/**
 * Attendance Register & Calendar API (resource-service :8044 via gatway-service :8080).
 */
export const attendanceApi = {
  registerRoster: (req: {
    courseId: string
    courseTitle?: string
    studentUserId?: string
    studentUsername?: string
    enrolledVia?: string
  }) => apiClient.post<CourseRosterDto>('/api/v1/attendance/roster', req),

  getRoster: (courseId: string) =>
    apiClient.get<CourseRosterDto[]>(`/api/v1/attendance/roster?courseId=${encodeURIComponent(courseId)}`),

  removeFromRoster: (courseId: string, studentUserId: string) =>
    apiClient.delete<void>(
      `/api/v1/attendance/roster?courseId=${encodeURIComponent(courseId)}&studentUserId=${encodeURIComponent(studentUserId)}`,
    ),

  markAttendance: (req: MarkAttendanceRequest) =>
    apiClient.post<AttendanceRecordDto[]>('/api/v1/attendance/records', req),

  getRecordsByDate: (courseId: string, sessionDate: string) =>
    apiClient.get<AttendanceRecordDto[]>(
      `/api/v1/attendance/records?courseId=${encodeURIComponent(courseId)}&sessionDate=${encodeURIComponent(sessionDate)}`,
    ),

  getMonthlySummary: (courseId: string, year: number, month: number, maxMarks = 10) =>
    apiClient.get<MonthlyAttendanceSummaryDto[]>(
      `/api/v1/attendance/monthly?courseId=${encodeURIComponent(courseId)}&year=${year}&month=${month}&maxMarks=${maxMarks}`,
    ),

  getCalendarEvents: (params?: { from?: string; to?: string; courseId?: string }) => {
    const query = new URLSearchParams()
    if (params?.from) query.set('from', params.from)
    if (params?.to) query.set('to', params.to)
    if (params?.courseId) query.set('courseId', params.courseId)
    const qs = query.toString()
    return apiClient.get<CalendarEventDto[]>(`/api/v1/attendance/calendar${qs ? `?${qs}` : ''}`)
  },

  createCalendarEvent: (req: UpsertCalendarEventRequest) =>
    apiClient.post<CalendarEventDto>('/api/v1/attendance/calendar', req),

  updateCalendarEvent: (eventId: string, req: UpsertCalendarEventRequest) =>
    apiClient.put<CalendarEventDto>(`/api/v1/attendance/calendar/${encodeURIComponent(eventId)}`, req),

  ensureLinkedNote: (eventId: string) =>
    apiClient.post<CalendarEventDto>(`/api/v1/attendance/calendar/${encodeURIComponent(eventId)}/note`, {}),

  deleteCalendarEvent: (eventId: string) =>
    apiClient.delete<void>(`/api/v1/attendance/calendar/${encodeURIComponent(eventId)}`),

  getDoubtSlots: () => apiClient.get<DoubtSlotDto[]>('/api/v1/attendance/slots'),

  createDoubtSlot: (req: CreateDoubtSlotRequest) =>
    apiClient.post<DoubtSlotDto>('/api/v1/attendance/slots', req),

  bookDoubtSlot: (slotId: string) =>
    apiClient.post<DoubtSlotDto>(`/api/v1/attendance/slots/${encodeURIComponent(slotId)}/book`, {}),
}
