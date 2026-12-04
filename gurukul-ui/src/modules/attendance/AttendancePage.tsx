import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { courseApi } from '../course/courseApi'
import type { CourseDto } from '../course/types'
import { NoteEditorPane } from '../resource/NoteEditorPane'
import { notesApi } from '../resource/notesApi'
import type { NoteDto } from '../resource/types'
import { attendanceApi } from './attendanceApi'
import type {
  AttendanceMode,
  AttendanceStatus,
  CalendarEventDto,
  CourseRosterDto,
  DoubtSlotDto,
  MonthlyAttendanceSummaryDto,
} from './types'

type ActiveTab = 'register' | 'monthly' | 'calendar'

function todayIso(): string {
  return new Date().toISOString().slice(0, 10)
}

export function AttendancePage() {
  const { user } = useAuth()
  const isStaff = Boolean(user && user.accessLevel <= 3)

  const [tab, setTab] = useState<ActiveTab>(isStaff ? 'register' : 'calendar')
  const [courses, setCourses] = useState<CourseDto[]>([])
  const [selectedCourseId, setSelectedCourseId] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  // Register state
  const [sessionDate, setSessionDate] = useState(todayIso())
  const [mode, setMode] = useState<AttendanceMode>('ONLINE')
  const [roster, setRoster] = useState<CourseRosterDto[]>([])
  const [statusMap, setStatusMap] = useState<Record<string, AttendanceStatus>>({})
  const [remarksMap, setRemarksMap] = useState<Record<string, string>>({})
  const [newStudentUsername, setNewStudentUsername] = useState('')
  const [savingRegister, setSavingRegister] = useState(false)

  // Monthly report state
  const now = new Date()
  const [reportYear, setReportYear] = useState(String(now.getFullYear()))
  const [reportMonth, setReportMonth] = useState(String(now.getMonth() + 1))
  const [maxMarks, setMaxMarks] = useState('10')
  const [monthlyRows, setMonthlyRows] = useState<MonthlyAttendanceSummaryDto[]>([])
  const [loadingMonthly, setLoadingMonthly] = useState(false)

  // Calendar & Linked Notes state
  const [events, setEvents] = useState<CalendarEventDto[]>([])
  const [doubtSlots, setDoubtSlots] = useState<DoubtSlotDto[]>([])
  const [slotStart, setSlotStart] = useState('16:00')
  const [slotEnd, setSlotEnd] = useState('16:15')
  const [slotTopic, setSlotTopic] = useState('')
  const [selectedDate, setSelectedDate] = useState(todayIso())
  const [calTitle, setCalTitle] = useState('')
  const [calDesc, setCalDesc] = useState('')
  const [calStart, setCalStart] = useState('09:00')
  const [calEnd, setCalEnd] = useState('10:00')
  const [calType, setCalType] = useState('CLASS')
  const [calMode, setCalMode] = useState<AttendanceMode>('ONLINE')
  const [calCourseId, setCalCourseId] = useState('')
  const [createLinkedNote, setCreateLinkedNote] = useState(true)
  const [savingEvent, setSavingEvent] = useState(false)

  // Embedded NoteEditorPane for Notion Calendar + Notes workflow
  const [activeLinkedNote, setActiveLinkedNote] = useState<NoteDto | null>(null)
  const [noteFileName, setNoteFileName] = useState('')
  const [noteFolderPath, setNoteFolderPath] = useState('')
  const [noteContent, setNoteContent] = useState('')
  const [savingNote, setSavingNote] = useState(false)
  const [noteMinimized, setNoteMinimized] = useState(false)
  const [noteMaximized, setNoteMaximized] = useState(false)

  const selectedCourse = useMemo(
    () => courses.find((c) => c.courseId === selectedCourseId) || null,
    [courses, selectedCourseId],
  )

  const loadCourses = useCallback(async () => {
    try {
      const list = await courseApi.getCourses()
      setCourses(list)
      if (list.length > 0 && !selectedCourseId) {
        setSelectedCourseId(list[0].courseId)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load courses')
    }
  }, [selectedCourseId])

  useEffect(() => {
    void loadCourses()
  }, [loadCourses])

  const loadRegisterData = useCallback(async () => {
    if (!selectedCourseId) return
    setError(null)
    try {
      const [rosterList, records] = await Promise.all([
        attendanceApi.getRoster(selectedCourseId),
        attendanceApi.getRecordsByDate(selectedCourseId, sessionDate),
      ])
      setRoster(rosterList)
      const nextStatus: Record<string, AttendanceStatus> = {}
      const nextRemarks: Record<string, string> = {}
      for (const m of rosterList) {
        nextStatus[m.studentUserId] = 'PRESENT'
        nextRemarks[m.studentUserId] = ''
      }
      for (const r of records) {
        nextStatus[r.studentUserId] = r.status
        nextRemarks[r.studentUserId] = r.remarks || ''
      }
      setStatusMap(nextStatus)
      setRemarksMap(nextRemarks)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load attendance register')
    }
  }, [selectedCourseId, sessionDate])

  useEffect(() => {
    if (tab === 'register' && selectedCourseId) {
      void loadRegisterData()
    }
  }, [tab, selectedCourseId, loadRegisterData])

  const loadMonthly = useCallback(async () => {
    if (!selectedCourseId) return
    setLoadingMonthly(true)
    setError(null)
    try {
      const rows = await attendanceApi.getMonthlySummary(
        selectedCourseId,
        Number(reportYear) || now.getFullYear(),
        Number(reportMonth) || now.getMonth() + 1,
        Number(maxMarks) || 10,
      )
      setMonthlyRows(rows)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load monthly attendance report')
    } finally {
      setLoadingMonthly(false)
    }
  }, [selectedCourseId, reportYear, reportMonth, maxMarks])

  useEffect(() => {
    if (tab === 'monthly' && selectedCourseId) {
      void loadMonthly()
    }
  }, [tab, selectedCourseId, loadMonthly])

  const loadCalendar = useCallback(async () => {
    try {
      const [list, slots] = await Promise.all([
        attendanceApi.getCalendarEvents(),
        attendanceApi.getDoubtSlots().catch(() => []),
      ])
      setEvents(list)
      setDoubtSlots(slots)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load calendar events')
    }
  }, [])

  const handlePublishSlot = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    try {
      const course = courses.find((c) => c.courseId === calCourseId)
      const created = await attendanceApi.createDoubtSlot({
        courseId: course?.courseId,
        courseTitle: course?.name,
        slotDate: selectedDate,
        startTime: slotStart,
        endTime: slotEnd,
        topic: slotTopic.trim() || '1-on-1 Doubt Clearing',
      })
      setSlotTopic('')
      setNotice(`Published 1-on-1 doubt slot on ${created.slotDate} (${created.startTime}–${created.endTime}).`)
      await loadCalendar()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to publish doubt slot')
    }
  }

  const handleBookSlot = async (slotId: string) => {
    setError(null)
    setNotice(null)
    try {
      const booked = await attendanceApi.bookDoubtSlot(slotId)
      setNotice(`Booked 1-on-1 slot with ${booked.teacherUsername} on ${booked.slotDate}! Added to your Calendar.`)
      await loadCalendar()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to book doubt slot')
    }
  }

  useEffect(() => {
    if (tab === 'calendar') {
      void loadCalendar()
    }
  }, [tab, loadCalendar])

  const handleAddStudentToRoster = async (e: FormEvent) => {
    e.preventDefault()
    if (!selectedCourseId || !newStudentUsername.trim()) return
    setError(null)
    setNotice(null)
    try {
      const username = newStudentUsername.trim()
      await attendanceApi.registerRoster({
        courseId: selectedCourseId,
        courseTitle: selectedCourse?.name,
        studentUserId: username,
        studentUsername: username,
        enrolledVia: 'MANUAL',
      })
      setNewStudentUsername('')
      setNotice(`Added "${username}" to ${selectedCourse?.name || 'course'} register.`)
      await loadRegisterData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to add student to register')
    }
  }

  const handleSaveRegister = async () => {
    if (!selectedCourseId || roster.length === 0) return
    setSavingRegister(true)
    setError(null)
    setNotice(null)
    try {
      await attendanceApi.markAttendance({
        courseId: selectedCourseId,
        courseTitle: selectedCourse?.name,
        sessionDate,
        mode,
        entries: roster.map((m) => ({
          studentUserId: m.studentUserId,
          studentUsername: m.studentUsername,
          status: statusMap[m.studentUserId] || 'PRESENT',
          remarks: remarksMap[m.studentUserId] || '',
        })),
      })
      setNotice(`Saved ${mode} attendance for ${roster.length} students on ${sessionDate}.`)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save attendance register')
    } finally {
      setSavingRegister(false)
    }
  }

  const handleCreateEvent = async (e: FormEvent) => {
    e.preventDefault()
    if (!calTitle.trim()) return
    setSavingEvent(true)
    setError(null)
    setNotice(null)
    try {
      const course = courses.find((c) => c.courseId === calCourseId)
      const created = await attendanceApi.createCalendarEvent({
        title: calTitle.trim(),
        description: calDesc.trim(),
        eventDate: selectedDate,
        startTime: calStart,
        endTime: calEnd,
        eventType: calType,
        mode: calMode,
        courseId: course?.courseId,
        courseTitle: course?.name,
        createLinkedNote,
      })
      setCalTitle('')
      setCalDesc('')
      setNotice(
        created.linkedNotePath
          ? `Scheduled "${created.title}" with linked note "${created.linkedNotePath}".`
          : `Scheduled "${created.title}".`,
      )
      await loadCalendar()
      if (created.linkedNoteId) {
        const note = await notesApi.getNoteById(created.linkedNoteId)
        setActiveLinkedNote(note)
        setNoteFileName(note.fileName)
        setNoteFolderPath(note.folderPath)
        setNoteContent(note.content)
        setNoteMinimized(false)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to schedule calendar event')
    } finally {
      setSavingEvent(false)
    }
  }

  const handleOpenLinkedNote = async (event: CalendarEventDto) => {
    setError(null)
    try {
      const ensured = event.linkedNoteId ? event : await attendanceApi.ensureLinkedNote(event.eventId)
      if (!ensured.linkedNoteId) return
      const note = await notesApi.getNoteById(ensured.linkedNoteId)
      setActiveLinkedNote(note)
      setNoteFileName(note.fileName)
      setNoteFolderPath(note.folderPath)
      setNoteContent(note.content)
      setNoteMinimized(false)
      if (!event.linkedNoteId) {
        await loadCalendar()
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to open linked note')
    }
  }

  const handleSaveLinkedNote = async (e: FormEvent) => {
    e.preventDefault()
    if (!activeLinkedNote || !noteFileName.trim()) return
    setSavingNote(true)
    setError(null)
    try {
      const updated = await notesApi.updateNote(activeLinkedNote.noteId, {
        fileName: noteFileName.trim(),
        folderPath: noteFolderPath.trim(),
        content: noteContent,
      })
      setActiveLinkedNote(updated)
      setNotice(`Saved linked note "${updated.fullPath}".`)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save linked note')
    } finally {
      setSavingNote(false)
    }
  }

  const eventsForSelectedDate = useMemo(
    () => events.filter((ev) => ev.eventDate === selectedDate),
    [events, selectedDate],
  )

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Resource Tool · Attendance &amp; Calendar</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">Attendance &amp; Calendar</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Online &amp; offline class attendance register, monthly attendance marks, and Notion-style calendar linked directly to your Notes.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 rounded-xl border border-outline-variant/60 bg-surface-low p-1">
          {isStaff && (
            <button
              type="button"
              onClick={() => setTab('register')}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold cursor-pointer transition-colors ${
                tab === 'register' ? 'bg-brand-container text-white' : 'text-ink-muted hover:text-ink'
              }`}
            >
              Attendance Register
            </button>
          )}
          <button
            type="button"
            onClick={() => setTab('monthly')}
            className={`rounded-lg px-3 py-1.5 text-xs font-semibold cursor-pointer transition-colors ${
              tab === 'monthly' ? 'bg-brand-container text-white' : 'text-ink-muted hover:text-ink'
            }`}
          >
            Monthly Report &amp; Marks
          </button>
          <button
            type="button"
            onClick={() => setTab('calendar')}
            className={`rounded-lg px-3 py-1.5 text-xs font-semibold cursor-pointer transition-colors ${
              tab === 'calendar' ? 'bg-brand-container text-white' : 'text-ink-muted hover:text-ink'
            }`}
          >
            Calendar &amp; Notes
          </button>
        </div>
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

      {/* TAB 1: ATTENDANCE REGISTER */}
      {tab === 'register' && isStaff && (
        <div className="space-y-4">
          <Card className="grid gap-4 sm:grid-cols-4 items-end">
            <Select
              label="Course Class"
              value={selectedCourseId}
              onChange={(e) => setSelectedCourseId(e.target.value)}
            >
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>
                  {c.name}
                </option>
              ))}
            </Select>

            <Input
              label="Session Date"
              type="date"
              value={sessionDate}
              onChange={(e) => setSessionDate(e.target.value)}
            />

            <Select
              label="Class Mode"
              value={mode}
              onChange={(e) => setMode(e.target.value as AttendanceMode)}
            >
              <option value="ONLINE">Online Class</option>
              <option value="OFFLINE">Offline / Classroom</option>
            </Select>

            <div className="flex gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  const allPresent: Record<string, AttendanceStatus> = {}
                  for (const m of roster) allPresent[m.studentUserId] = 'PRESENT'
                  setStatusMap(allPresent)
                }}
              >
                All Present
              </Button>
              <Button type="button" onClick={handleSaveRegister} disabled={savingRegister || roster.length === 0}>
                {savingRegister ? 'Saving...' : 'Save Register'}
              </Button>
            </div>
          </Card>

          <Card className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="font-display text-base font-bold text-ink">
                  Class Roster ({roster.length} students)
                </h2>
                <p className="text-xs text-ink-muted">
                  Students who register for a course appear here automatically; you can also add students manually for offline classes.
                </p>
              </div>
              <form onSubmit={handleAddStudentToRoster} className="flex items-center gap-2">
                <input
                  type="text"
                  placeholder="Student username..."
                  value={newStudentUsername}
                  onChange={(e) => setNewStudentUsername(e.target.value)}
                  className="rounded-lg border border-outline-variant bg-surface-low px-3 py-1.5 text-xs text-ink focus:border-brand focus:outline-none"
                />
                <Button type="submit" variant="outline" className="text-xs">
                  + Add Student
                </Button>
              </form>
            </div>

            {roster.length > 0 ? (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-outline-variant/60 text-ink-muted uppercase">
                      <th className="py-2 pr-3">Student</th>
                      <th className="py-2 pr-3">Source</th>
                      <th className="py-2 pr-3">Status ({mode})</th>
                      <th className="py-2">Remarks</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-outline-variant/40">
                    {roster.map((m) => {
                      const st = statusMap[m.studentUserId] || 'PRESENT'
                      return (
                        <tr key={m.rosterId}>
                          <td className="py-2.5 pr-3 font-semibold text-ink">{m.studentUsername}</td>
                          <td className="py-2.5 pr-3 font-mono text-[11px] text-ink-muted">{m.enrolledVia}</td>
                          <td className="py-2.5 pr-3">
                            <div className="flex flex-wrap gap-1">
                              {(['PRESENT', 'LATE', 'ABSENT', 'EXCUSED'] as AttendanceStatus[]).map((opt) => (
                                <button
                                  key={opt}
                                  type="button"
                                  onClick={() => setStatusMap((prev) => ({ ...prev, [m.studentUserId]: opt }))}
                                  className={`rounded-md px-2 py-1 text-[11px] font-semibold cursor-pointer border ${
                                    st === opt
                                      ? opt === 'ABSENT'
                                        ? 'border-danger bg-danger-container text-on-danger-container'
                                        : 'border-brand bg-tertiary-container text-on-tertiary-container'
                                      : 'border-outline-variant/60 text-ink-muted hover:text-ink'
                                  }`}
                                >
                                  {opt}
                                </button>
                              ))}
                            </div>
                          </td>
                          <td className="py-2.5">
                            <input
                              type="text"
                              placeholder="Optional note..."
                              value={remarksMap[m.studentUserId] || ''}
                              onChange={(e) =>
                                setRemarksMap((prev) => ({ ...prev, [m.studentUserId]: e.target.value }))
                              }
                              className="w-full rounded-md border border-outline-variant/60 bg-surface-low px-2.5 py-1 text-xs text-ink focus:border-brand focus:outline-none"
                            />
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="py-6 text-center text-xs text-ink-muted">
                No students registered for this course yet. Students are added when they open the course, or use &ldquo;+ Add Student&rdquo;.
              </p>
            )}
          </Card>
        </div>
      )}

      {/* TAB 2: MONTHLY REPORT & MARKS */}
      {tab === 'monthly' && (
        <div className="space-y-4">
          <Card className="grid gap-4 sm:grid-cols-5 items-end">
            <Select
              label="Course Class"
              value={selectedCourseId}
              onChange={(e) => setSelectedCourseId(e.target.value)}
            >
              {courses.map((c) => (
                <option key={c.courseId} value={c.courseId}>
                  {c.name}
                </option>
              ))}
            </Select>
            <Input
              label="Year"
              type="number"
              value={reportYear}
              onChange={(e) => setReportYear(e.target.value)}
            />
            <Input
              label="Month (1-12)"
              type="number"
              min="1"
              max="12"
              value={reportMonth}
              onChange={(e) => setReportMonth(e.target.value)}
            />
            <Input
              label="Max Attendance Marks"
              type="number"
              min="1"
              value={maxMarks}
              onChange={(e) => setMaxMarks(e.target.value)}
            />
            <Button type="button" onClick={loadMonthly} disabled={loadingMonthly}>
              {loadingMonthly ? 'Loading...' : 'Calculate Marks'}
            </Button>
          </Card>

          <Card>
            <h2 className="font-display text-base font-bold text-ink mb-3">
              Monthly Attendance &amp; Marks ({reportYear}-{String(reportMonth).padStart(2, '0')})
            </h2>
            {monthlyRows.length > 0 ? (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-outline-variant/60 text-ink-muted uppercase">
                      <th className="py-2 pr-3">Student</th>
                      <th className="py-2 pr-3">Sessions</th>
                      <th className="py-2 pr-3">Present</th>
                      <th className="py-2 pr-3">Late</th>
                      <th className="py-2 pr-3">Absent</th>
                      <th className="py-2 pr-3">Excused</th>
                      <th className="py-2 pr-3">Attendance %</th>
                      <th className="py-2">Suggested Marks</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-outline-variant/40">
                    {monthlyRows.map((r) => (
                      <tr key={r.studentUserId}>
                        <td className="py-2.5 pr-3 font-semibold text-ink">{r.studentUsername}</td>
                        <td className="py-2.5 pr-3 font-mono">{r.totalSessions}</td>
                        <td className="py-2.5 pr-3 font-mono text-success">{r.presentCount}</td>
                        <td className="py-2.5 pr-3 font-mono">{r.lateCount}</td>
                        <td className="py-2.5 pr-3 font-mono text-danger">{r.absentCount}</td>
                        <td className="py-2.5 pr-3 font-mono">{r.excusedCount}</td>
                        <td className="py-2.5 pr-3 font-mono font-semibold">{r.attendancePercentage}%</td>
                        <td className="py-2.5">
                          <Badge tone={r.attendancePercentage >= 75 ? 'success' : 'neutral'}>
                            {r.suggestedMarks} / {r.maxMarks}
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p className="py-6 text-center text-xs text-ink-muted">
                No attendance entries recorded for this course in the selected month.
              </p>
            )}
          </Card>
        </div>
      )}

      {/* TAB 3: NOTION-STYLE CALENDAR + NOTES INTEGRATION */}
      {tab === 'calendar' && (
        <div className="grid gap-4 lg:grid-cols-12 items-start">
          {/* Left: Schedule & Day Events */}
          <Card className="lg:col-span-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="font-display text-base font-bold text-ink">Schedule &amp; Events</h2>
              <Link to="/notes" className="text-xs font-semibold text-brand hover:underline">
                Open Notes IDE →
              </Link>
            </div>

            <Input
              label="Selected Date"
              type="date"
              value={selectedDate}
              onChange={(e) => setSelectedDate(e.target.value)}
            />

            <form onSubmit={handleCreateEvent} className="space-y-3 rounded-xl border border-outline-variant/60 bg-surface-low p-3">
              <p className="text-xs font-semibold text-ink">New Calendar Entry</p>
              <Input
                label="Title"
                placeholder="e.g. Spring Boot Live Class"
                value={calTitle}
                onChange={(e) => setCalTitle(e.target.value)}
                required
              />
              <div className="grid gap-2 sm:grid-cols-2">
                <Input label="Start" type="time" value={calStart} onChange={(e) => setCalStart(e.target.value)} />
                <Input label="End" type="time" value={calEnd} onChange={(e) => setCalEnd(e.target.value)} />
              </div>
              <div className="grid gap-2 sm:grid-cols-3">
                <Select label="Type" value={calType} onChange={(e) => setCalType(e.target.value)}>
                  <option value="CLASS">CLASS</option>
                  <option value="STUDY">STUDY</option>
                  <option value="EXAM">EXAM</option>
                  <option value="DEADLINE">DEADLINE</option>
                </Select>
                <Select
                  label="Mode"
                  value={calMode}
                  onChange={(e) => setCalMode(e.target.value as AttendanceMode)}
                >
                  <option value="ONLINE">ONLINE</option>
                  <option value="OFFLINE">OFFLINE</option>
                </Select>
                <Select label="Course" value={calCourseId} onChange={(e) => setCalCourseId(e.target.value)}>
                  <option value="">Personal</option>
                  {courses.map((c) => (
                    <option key={c.courseId} value={c.courseId}>
                      {c.name}
                    </option>
                  ))}
                </Select>
              </div>
              <Input
                label="Agenda / Description"
                placeholder="Topics or goals..."
                value={calDesc}
                onChange={(e) => setCalDesc(e.target.value)}
              />
              <label className="flex items-center gap-2 text-xs text-ink">
                <input
                  type="checkbox"
                  checked={createLinkedNote}
                  onChange={(e) => setCreateLinkedNote(e.target.checked)}
                />
                Auto-create &amp; link a Markdown Note (Notion style)
              </label>
              <Button type="submit" className="w-full" disabled={savingEvent}>
                {savingEvent ? 'Scheduling...' : 'Add to Calendar'}
              </Button>
            </form>

            <div className="space-y-2">
              <p className="text-xs font-semibold text-ink-muted uppercase">
                Events on {selectedDate} ({eventsForSelectedDate.length})
              </p>
              {eventsForSelectedDate.map((ev) => (
                <div
                  key={ev.eventId}
                  className="rounded-xl border border-outline-variant/60 bg-surface-low p-3 space-y-1.5"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-sm font-semibold text-ink">{ev.title}</p>
                      <p className="font-mono text-[11px] text-ink-muted">
                        {ev.startTime}–{ev.endTime} · {ev.eventType} · {ev.mode || 'ONLINE'}
                        {ev.courseTitle ? ` · ${ev.courseTitle}` : ''}
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      className="px-2 py-1 text-[11px]"
                      onClick={() => handleOpenLinkedNote(ev)}
                    >
                      {ev.linkedNoteId ? 'Open Note' : '+ Link Note'}
                    </Button>
                  </div>
                  {ev.linkedNotePath && (
                    <p className="font-mono text-[10px] text-brand truncate">
                      📄 {ev.linkedNotePath}
                    </p>
                  )}
                </div>
              ))}
              {eventsForSelectedDate.length === 0 && (
                <p className="text-xs text-ink-muted py-3">
                  No events scheduled for {selectedDate}.
                </p>
              )}
            </div>
          </Card>

          {/* Right: Linked Notion-Style Note Editor & 1-on-1 Doubt Slots */}
          <div className="lg:col-span-7 space-y-4">
            {activeLinkedNote ? (
              <NoteEditorPane
                fileName={noteFileName}
                folderPath={noteFolderPath}
                fullPath={activeLinkedNote.fullPath}
                content={noteContent}
                courseTitle={activeLinkedNote.courseTitle}
                folderSuggestions={[]}
                isEditingExisting
                saving={savingNote}
                minimized={noteMinimized}
                maximized={noteMaximized}
                onToggleMinimize={() => setNoteMinimized((m) => !m)}
                onToggleMaximize={() => setNoteMaximized((m) => !m)}
                onFileNameChange={setNoteFileName}
                onFolderPathChange={setNoteFolderPath}
                onContentChange={setNoteContent}
                onSave={handleSaveLinkedNote}
              />
            ) : (
              <Card className="py-12 text-center space-y-2">
                <p className="font-display text-base font-semibold text-ink">
                  Calendar + Notes Workspace
                </p>
                <p className="text-xs text-ink-muted max-w-md mx-auto">
                  Schedule an event with &ldquo;Auto-create &amp; link a Markdown Note&rdquo; or click <strong>Open Note</strong> on any calendar event to edit its meeting/lecture notes right here.
                </p>
              </Card>
            )}

            {/* 1-on-1 Doubt Slot Booking */}
            <Card className="space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="font-display text-sm font-bold text-ink">1-on-1 Doubt Slot Booking</h3>
                  <p className="text-xs text-ink-muted">
                    Teachers publish 15-minute office-hour slots; students book in one click with automatic Calendar &amp; Note sync.
                  </p>
                </div>
                <Badge tone="brand">{doubtSlots.filter((s) => s.status === 'AVAILABLE').length} available</Badge>
              </div>

              {isStaff && (
                <form onSubmit={handlePublishSlot} className="grid gap-2 sm:grid-cols-4 items-end rounded-xl border border-outline-variant/60 bg-surface-low p-3">
                  <Input label="Start" type="time" value={slotStart} onChange={(e) => setSlotStart(e.target.value)} />
                  <Input label="End" type="time" value={slotEnd} onChange={(e) => setSlotEnd(e.target.value)} />
                  <Input
                    label="Topic"
                    placeholder="e.g. Generics Q&A"
                    value={slotTopic}
                    onChange={(e) => setSlotTopic(e.target.value)}
                  />
                  <Button type="submit">Publish Slot</Button>
                </form>
              )}

              <div className="space-y-2">
                {doubtSlots.map((slot) => (
                  <div
                    key={slot.slotId}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-outline-variant/60 bg-surface-low px-3 py-2.5 text-xs"
                  >
                    <div>
                      <p className="font-semibold text-ink">
                        {slot.topic} · <span className="font-mono">{slot.slotDate} {slot.startTime}–{slot.endTime}</span>
                      </p>
                      <p className="text-[11px] text-ink-muted">
                        Teacher: {slot.teacherUsername}
                        {slot.courseTitle ? ` · ${slot.courseTitle}` : ''}
                        {slot.bookedByUsername ? ` · Booked by ${slot.bookedByUsername}` : ''}
                      </p>
                    </div>
                    {slot.status === 'AVAILABLE' ? (
                      <Button
                        type="button"
                        variant="outline"
                        className="px-2.5 py-1 text-xs"
                        onClick={() => handleBookSlot(slot.slotId)}
                      >
                        Book 15-Min Doubt Slot
                      </Button>
                    ) : (
                      <Badge tone="success">BOOKED</Badge>
                    )}
                  </div>
                ))}
                {doubtSlots.length === 0 && (
                  <p className="text-xs text-ink-muted py-2">No 1-on-1 doubt slots published yet.</p>
                )}
              </div>
            </Card>
          </div>
        </div>
      )}
    </div>
  )
}
