export type AttendanceMode = 'ONLINE' | 'OFFLINE'
export type AttendanceStatus = 'PRESENT' | 'ABSENT' | 'LATE' | 'EXCUSED'

export interface CourseRosterDto {
  rosterId: string
  companyId: number
  courseId: string
  courseTitle?: string | null
  studentUserId: string
  studentUsername: string
  enrolledVia: string
  enrolledAt: string
}

export interface AttendanceRecordDto {
  recordId: string
  companyId: number
  courseId: string
  courseTitle?: string | null
  sessionDate: string
  mode: AttendanceMode
  studentUserId: string
  studentUsername: string
  status: AttendanceStatus
  markedBy?: string | null
  remarks?: string | null
}

export interface MarkAttendanceRequest {
  courseId: string
  courseTitle?: string
  sessionDate: string
  mode: AttendanceMode
  entries: {
    studentUserId: string
    studentUsername: string
    status: AttendanceStatus
    remarks?: string
  }[]
}

export interface MonthlyAttendanceSummaryDto {
  courseId: string
  courseTitle?: string | null
  year: number
  month: number
  studentUserId: string
  studentUsername: string
  totalSessions: number
  presentCount: number
  lateCount: number
  absentCount: number
  excusedCount: number
  attendancePercentage: number
  maxMarks: number
  suggestedMarks: number
}

export interface CalendarEventDto {
  eventId: string
  companyId: number
  userId: string
  username?: string | null
  title: string
  description?: string | null
  eventDate: string
  startTime: string
  endTime: string
  eventType: string
  mode?: AttendanceMode | null
  courseId?: string | null
  courseTitle?: string | null
  linkedNoteId?: string | null
  linkedNotePath?: string | null
}

export interface UpsertCalendarEventRequest {
  title: string
  description?: string
  eventDate: string
  startTime?: string
  endTime?: string
  eventType?: string
  mode?: AttendanceMode
  courseId?: string
  courseTitle?: string
  linkedNoteId?: string
  linkedNotePath?: string
  createLinkedNote?: boolean
}
