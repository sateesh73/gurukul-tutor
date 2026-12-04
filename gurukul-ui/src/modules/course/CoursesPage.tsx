import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { quizApi } from '../quiz/quizApi'
import type { QuizSummaryDto } from '../quiz/types'
import { attendanceApi } from '../attendance/attendanceApi'
import { CourseChatPanel } from '../chat/CourseChatPanel'
import { CourseNotesPanel } from '../resource/CourseNotesPanel'
import type { SubscriptionPackage } from '../subscription/types'
import { courseApi } from './courseApi'
import type {
  CourseDto,
  CourseStatus,
  EnrollmentProgressDto,
  LessonContentDto,
  LessonType,
} from './types'

export function CoursesPage() {
  const { user } = useAuth()
  const isStaff = Boolean(user && user.accessLevel <= 3)

  const [courses, setCourses] = useState<CourseDto[]>([])
  const [progressMap, setProgressMap] = useState<Record<string, EnrollmentProgressDto>>({})
  const [selectedCourse, setSelectedCourse] = useState<CourseDto | null>(null)
  const [courseQuizzes, setCourseQuizzes] = useState<QuizSummaryDto[]>([])
  const [activeLessonContent, setActiveLessonContent] = useState<LessonContentDto | null>(null)

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  // Course creation / edit form
  const [courseName, setCourseName] = useState('')
  const [courseDesc, setCourseDesc] = useState('')
  const [coursePrice, setCoursePrice] = useState('49.00')
  const [coursePkg, setCoursePkg] = useState<SubscriptionPackage>('GOLD')
  const [courseStatus, setCourseStatus] = useState<CourseStatus>('PUBLISHED')
  const [moduleTitle, setModuleTitle] = useState('Module 1: Foundations')
  const [savingCourse, setSavingCourse] = useState(false)

  // Course search & filter state
  const [searchQuery, setSearchQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<'ALL' | CourseStatus>('ALL')
  const [pkgFilter, setPkgFilter] = useState<'ALL' | SubscriptionPackage>('ALL')

  // Lesson & module creation form
  const [targetModuleId, setTargetModuleId] = useState('')
  const [newModuleTitle, setNewModuleTitle] = useState('')
  const [savingModule, setSavingModule] = useState(false)
  const [lessonTitle, setLessonTitle] = useState('')
  const [lessonType, setLessonType] = useState<LessonType>('TEXT')
  const [lessonDuration, setLessonDuration] = useState('15')
  const [lessonText, setLessonText] = useState('')
  const [lessonVideoUrl, setLessonVideoUrl] = useState('')
  const [lessonPreview, setLessonPreview] = useState(false)
  const [lessonFile, setLessonFile] = useState<File | null>(null)
  const [savingLesson, setSavingLesson] = useState(false)

  const loadCourses = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [courseList, myProgress] = await Promise.all([
        courseApi.getCourses(),
        courseApi.getMyProgress().catch(() => []),
      ])
      setCourses(courseList)
      const map: Record<string, EnrollmentProgressDto> = {}
      for (const p of myProgress) {
        map[p.courseId] = p
      }
      setProgressMap(map)
      if (selectedCourse) {
        const refreshed = courseList.find((c) => c.courseId === selectedCourse.courseId) || null
        setSelectedCourse(refreshed)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load courses')
    } finally {
      setLoading(false)
    }
  }, [selectedCourse])

  useEffect(() => {
    void loadCourses()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (!selectedCourse?.courseId) {
      setCourseQuizzes([])
      return
    }
    if (!isStaff && selectedCourse.name) {
      attendanceApi
        .registerRoster({
          courseId: selectedCourse.courseId,
          courseTitle: selectedCourse.name,
          enrolledVia: 'COURSE',
        })
        .catch(() => undefined)
    }
    let cancelled = false
    quizApi
      .getQuizzes(selectedCourse.courseId)
      .then((list) => {
        if (!cancelled) setCourseQuizzes(list)
      })
      .catch(() => {
        if (!cancelled) setCourseQuizzes([])
      })
    return () => {
      cancelled = true
    }
  }, [selectedCourse?.courseId])

  const handleCreateCourse = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSavingCourse(true)
    try {
      const created = await courseApi.createCourse({
        name: courseName.trim(),
        description: courseDesc.trim(),
        price: Number(coursePrice),
        subscriptionPackage: coursePkg,
        status: courseStatus,
        modules: [
          {
            moduleId: `mod-${Date.now()}`,
            title: moduleTitle.trim() || 'Module 1',
            orderIndex: 1,
            lessons: [],
          },
        ],
      })
      setCourseName('')
      setCourseDesc('')
      setNotice(`Created course "${created.name}".`)
      setSelectedCourse(created)
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to create course')
    } finally {
      setSavingCourse(false)
    }
  }

  const handleStatusChange = async (courseId: string, status: CourseStatus) => {
    setError(null)
    try {
      await courseApi.updateCourseStatus(courseId, status)
      setNotice(`Updated course status to ${status}.`)
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to update status')
    }
  }

  const handleDeleteCourse = async (courseId: string) => {
    setError(null)
    try {
      await courseApi.deleteCourse(courseId)
      if (selectedCourse?.courseId === courseId) {
        setSelectedCourse(null)
        setActiveLessonContent(null)
      }
      setNotice('Course deleted.')
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete course')
    }
  }

  useEffect(() => {
    if (selectedCourse?.modules?.length) {
      const stillExists = selectedCourse.modules.some((m) => m.moduleId === targetModuleId)
      if (!stillExists) {
        setTargetModuleId(selectedCourse.modules[0].moduleId)
      }
    } else {
      setTargetModuleId('')
    }
  }, [selectedCourse, targetModuleId])

  const handleAddModule = async (e: FormEvent) => {
    e.preventDefault()
    if (!selectedCourse || !newModuleTitle.trim()) return
    setError(null)
    setNotice(null)
    setSavingModule(true)
    try {
      const nextModules = [
        ...(selectedCourse.modules || []),
        {
          moduleId: `mod-${Date.now()}`,
          title: newModuleTitle.trim(),
          orderIndex: (selectedCourse.modules?.length || 0) + 1,
          lessons: [],
        },
      ]
      const updated = await courseApi.updateCourse(selectedCourse.courseId, {
        name: selectedCourse.name,
        description: selectedCourse.description,
        price: selectedCourse.price,
        subscriptionPackage: selectedCourse.subscriptionPackage,
        status: selectedCourse.status,
        modules: nextModules,
      })
      setSelectedCourse(updated)
      setTargetModuleId(nextModules[nextModules.length - 1].moduleId)
      setNewModuleTitle('')
      setNotice('Added module to curriculum.')
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to add module')
    } finally {
      setSavingModule(false)
    }
  }

  const handleAddLesson = async (e: FormEvent) => {
    e.preventDefault()
    if (!selectedCourse || !selectedCourse.modules?.length) return
    const moduleId = targetModuleId || selectedCourse.modules[0].moduleId
    setError(null)
    setNotice(null)
    setSavingLesson(true)
    try {
      if (lessonType === 'VIDEO' && lessonFile) {
        await courseApi.uploadVideoLesson(selectedCourse.courseId, moduleId, {
          file: lessonFile,
          title: lessonTitle.trim(),
          durationMinutes: Number(lessonDuration) || 0,
          preview: lessonPreview,
          textContent: lessonText.trim() || undefined,
        })
      } else {
        await courseApi.addLesson(selectedCourse.courseId, moduleId, {
          title: lessonTitle.trim(),
          type: lessonType,
          durationMinutes: Number(lessonDuration) || 0,
          preview: lessonPreview,
          textContent: lessonText.trim() || undefined,
          ...(lessonType === 'VIDEO' && lessonVideoUrl.trim()
            ? { videoUrl: lessonVideoUrl.trim() }
            : {}),
        })
      }
      setLessonTitle('')
      setLessonText('')
      setLessonVideoUrl('')
      setLessonPreview(false)
      setLessonFile(null)
      setNotice('Lesson added to curriculum.')
      const updated = await courseApi.getCourseById(selectedCourse.courseId)
      setSelectedCourse(updated)
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to add lesson')
    } finally {
      setSavingLesson(false)
    }
  }

  const handleOpenLesson = async (courseId: string, lessonId: string) => {
    setError(null)
    try {
      const content = await courseApi.getLessonContent(courseId, lessonId)
      setActiveLessonContent(content)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load lesson content')
    }
  }

  const handleCompleteLesson = async (courseId: string, lessonId: string) => {
    setError(null)
    try {
      const progress = await courseApi.completeLesson(courseId, lessonId)
      setProgressMap((prev) => ({ ...prev, [courseId]: progress }))
      setNotice(`Progress: ${Math.round(progress.progressPercent)}%`)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to mark lesson complete')
    }
  }

  const handleDeleteLesson = async (courseId: string, moduleId: string, lessonId: string) => {
    setError(null)
    try {
      await courseApi.deleteLesson(courseId, moduleId, lessonId)
      const updated = await courseApi.getCourseById(courseId)
      setSelectedCourse(updated)
      await loadCourses()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete lesson')
    }
  }

  const filteredCourses = courses.filter((course) => {
    const matchesSearch =
      !searchQuery.trim() ||
      course.name.toLowerCase().includes(searchQuery.trim().toLowerCase()) ||
      (course.description || '').toLowerCase().includes(searchQuery.trim().toLowerCase())
    const matchesStatus = statusFilter === 'ALL' || course.status === statusFilter
    const matchesPkg = pkgFilter === 'ALL' || course.subscriptionPackage === pkgFilter
    return matchesSearch && matchesStatus && matchesPkg
  })

  const completedCoursesCount = Object.values(progressMap).filter((p) => p.completed).length

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="tertiary">Courses &amp; Curriculum</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">
            Courses &amp; Lessons
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Browse company courses, upload video or text lessons, and earn completion certificates.
          </p>
        </div>
        <div className="flex items-center gap-2">
          {completedCoursesCount > 0 && (
            <Badge tone="success">{completedCoursesCount} Completed</Badge>
          )}
          <Button variant="outline" onClick={loadCourses} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </Button>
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

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Course List */}
        <Card className={isStaff ? 'lg:col-span-2 space-y-4' : 'lg:col-span-3 space-y-4'}>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h2 className="font-display text-lg font-semibold text-ink">Course Catalog</h2>
            <span className="font-mono text-xs text-ink-muted">
              {filteredCourses.length} of {courses.length} courses
            </span>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <Input
              label="Search"
              placeholder="Search courses..."
              aria-label="Search courses"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
            <Select
              label="Status"
              aria-label="Filter by status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as 'ALL' | CourseStatus)}
            >
              <option value="ALL">All Statuses</option>
              <option value="PUBLISHED">Published</option>
              <option value="DRAFT">Draft</option>
              <option value="ARCHIVED">Archived</option>
            </Select>
            <Select
              label="Tier"
              aria-label="Filter by tier"
              value={pkgFilter}
              onChange={(e) => setPkgFilter(e.target.value as 'ALL' | SubscriptionPackage)}
            >
              <option value="ALL">All Tiers</option>
              <option value="SILVER">SILVER</option>
              <option value="GOLD">GOLD</option>
              <option value="PLATINUM">PLATINUM</option>
            </Select>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            {filteredCourses.map((course) => {
              const progress = progressMap[course.courseId]
              const isSelected = selectedCourse?.courseId === course.courseId
              return (
                <div
                  key={course.courseId}
                  className={`rounded-xl border p-4 space-y-3 transition-colors ${
                    isSelected
                      ? 'border-brand bg-surface-low'
                      : 'border-outline-variant/60 bg-surface-lowest'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <h3 className="font-display text-base font-semibold text-ink">
                        {course.name}
                      </h3>
                      <p className="text-xs text-ink-muted line-clamp-2 mt-0.5">
                        {course.description || 'No description provided.'}
                      </p>
                    </div>
                    <Badge tone={course.status === 'PUBLISHED' ? 'success' : 'neutral'}>
                      {course.status}
                    </Badge>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 text-xs font-mono text-ink-muted">
                    <span>${Number(course.price).toFixed(2)}</span>
                    <span>·</span>
                    <span>{course.subscriptionPackage}</span>
                    {progress && (
                      <>
                        <span>·</span>
                        <span className="text-success font-semibold">
                          {Math.round(progress.progressPercent)}% done
                        </span>
                      </>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-2 pt-1">
                    <Button
                      type="button"
                      variant="outline"
                      className="px-3 py-1 text-xs"
                      onClick={() => {
                        setSelectedCourse(course)
                        setActiveLessonContent(null)
                      }}
                    >
                      Open Curriculum
                    </Button>
                    {isStaff && (
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs text-brand"
                        onClick={() => {
                          setSelectedCourse(course)
                          setActiveLessonContent(null)
                          setLessonType('VIDEO')
                        }}
                      >
                        + Video Lesson
                      </Button>
                    )}
                    {isStaff && course.status !== 'PUBLISHED' && (
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs"
                        onClick={() => handleStatusChange(course.courseId, 'PUBLISHED')}
                      >
                        Publish
                      </Button>
                    )}
                    {isStaff && (
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs text-danger"
                        onClick={() => handleDeleteCourse(course.courseId)}
                      >
                        Delete
                      </Button>
                    )}
                  </div>
                </div>
              )
            })}
            {!loading && filteredCourses.length === 0 && (
              <p className="text-sm text-ink-muted col-span-2 py-6 text-center">
                {courses.length === 0 ? 'No courses available yet.' : 'No courses match your filters.'}
              </p>
            )}
          </div>
        </Card>

        {/* Create Course Form (Staff only) */}
        {isStaff && (
          <Card>
            <h2 className="font-display text-lg font-semibold text-ink">Create Course</h2>
            <p className="mt-1 text-xs text-ink-muted">
              Publish a new course scoped to your company.
            </p>
            <form onSubmit={handleCreateCourse} className="mt-5 space-y-4">
              <Input
                label="Course Title"
                placeholder="e.g. Calculus & Linear Algebra"
                value={courseName}
                onChange={(e) => setCourseName(e.target.value)}
                required
              />
              <Input
                label="Description"
                placeholder="Core engineering mathematics"
                value={courseDesc}
                onChange={(e) => setCourseDesc(e.target.value)}
              />
              <Input
                label="Initial Module Title"
                value={moduleTitle}
                onChange={(e) => setModuleTitle(e.target.value)}
                required
              />
              <div className="grid grid-cols-2 gap-3">
                <Input
                  label="Price (USD)"
                  type="number"
                  step="0.01"
                  min="0"
                  value={coursePrice}
                  onChange={(e) => setCoursePrice(e.target.value)}
                  required
                />
                <Select
                  label="Package Tier"
                  value={coursePkg}
                  onChange={(e) => setCoursePkg(e.target.value as SubscriptionPackage)}
                >
                  <option value="NONE">NONE</option>
                  <option value="SILVER">SILVER</option>
                  <option value="GOLD">GOLD</option>
                  <option value="PLATINUM">PLATINUM</option>
                </Select>
              </div>
              <Select
                label="Initial Status"
                value={courseStatus}
                onChange={(e) => setCourseStatus(e.target.value as CourseStatus)}
              >
                <option value="PUBLISHED">PUBLISHED</option>
                <option value="DRAFT">DRAFT</option>
              </Select>
              <Button type="submit" className="w-full" disabled={savingCourse}>
                {savingCourse ? 'Creating...' : 'Create Course'}
              </Button>
            </form>
          </Card>
        )}
      </div>

      {/* Selected Course Udemy-Inspired Hero + 2-Column Curriculum & Studio */}
      {selectedCourse && (() => {
        const allLessons = selectedCourse.modules?.flatMap((m) => m.lessons || []) || []
        const totalDuration = allLessons.reduce((sum, l) => sum + (l.durationMinutes || 0), 0)
        const firstVideoLesson = allLessons.find((l) => l.type === 'VIDEO')
        const courseProgress = progressMap[selectedCourse.courseId]

        return (
          <div className="space-y-6">
            {/* Dark Spruce Hero Banner */}
            <div className="rounded-2xl bg-[#00262B] text-white p-6 sm:p-8 shadow-sm">
              <div className="grid gap-6 lg:grid-cols-3 lg:items-center">
                <div className="lg:col-span-2 space-y-3">
                  <div className="flex flex-wrap items-center gap-2 text-xs">
                    <span className="rounded-full bg-white/15 px-2.5 py-0.5 font-semibold text-white">
                      {selectedCourse.category || 'Curriculum'}
                    </span>
                    <span className="rounded-full bg-[#D2471F] px-2.5 py-0.5 font-semibold text-white">
                      {selectedCourse.subscriptionPackage}
                    </span>
                    <span className="rounded-full bg-white/10 px-2.5 py-0.5 font-mono text-white/90">
                      {selectedCourse.status}
                    </span>
                  </div>

                  <h2 className="font-display text-2xl sm:text-3xl font-bold tracking-tight text-white">
                    {selectedCourse.name}
                  </h2>
                  <p className="text-sm text-white/80 max-w-2xl leading-relaxed">
                    {selectedCourse.description || 'Structured multi-module course with video lectures, notes, and assessments.'}
                  </p>

                  <div className="flex flex-wrap items-center gap-4 pt-1 text-xs text-white/85 font-mono">
                    <span>{selectedCourse.modules?.length || 0} modules</span>
                    <span>·</span>
                    <span>{allLessons.length} lessons</span>
                    <span>·</span>
                    <span>{totalDuration} min total</span>
                    {courseProgress && (
                      <>
                        <span>·</span>
                        <span className="text-[#6ED3C6] font-semibold">
                          {Math.round(courseProgress.progressPercent)}% complete
                        </span>
                      </>
                    )}
                  </div>
                </div>

                {/* Udemy-style Right Preview / Price Card */}
                <div className="rounded-xl bg-surface-lowest text-ink p-5 shadow-md space-y-3 border border-outline-variant/40">
                  <div className="flex items-baseline justify-between">
                    <div>
                      <span className="font-display text-2xl font-bold tabular-nums text-ink">
                        ${Number(selectedCourse.price).toFixed(2)}
                      </span>
                      <span className="ml-1.5 text-xs text-ink-muted">
                        · {selectedCourse.subscriptionPackage} Tier
                      </span>
                    </div>
                    {courseProgress?.certificateId && (
                      <Badge tone="success">
                        Certificate: {courseProgress.certificateId}
                      </Badge>
                    )}
                  </div>

                  {courseProgress && (
                    <div className="space-y-1">
                      <div className="h-2 w-full rounded-full bg-surface-container overflow-hidden">
                        <div
                          className="h-full bg-success transition-all"
                          style={{ width: `${Math.min(100, Math.round(courseProgress.progressPercent))}%` }}
                        />
                      </div>
                      <p className="text-[11px] text-ink-muted">
                        {courseProgress.completedLessonIds?.length || 0} of {allLessons.length} lessons completed
                      </p>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2 pt-1">
                    {firstVideoLesson && (
                      <Button
                        type="button"
                        className="flex-1 text-xs"
                        onClick={() => handleOpenLesson(selectedCourse.courseId, firstVideoLesson.lessonId)}
                      >
                        Preview Video
                      </Button>
                    )}
                    {isStaff && (
                      <Button
                        type="button"
                        variant="outline"
                        className="flex-1 text-xs"
                        onClick={() => setLessonType('VIDEO')}
                      >
                        + Add Video
                      </Button>
                    )}
                  </div>
                </div>
              </div>
            </div>

            <div className="grid gap-6 lg:grid-cols-3">
              <div className="lg:col-span-2 space-y-6">
                {courseProgress?.completed && courseProgress?.certificateId && (
                  <div className="rounded-xl border border-success/50 bg-success-container/40 p-4 flex flex-wrap items-center justify-between gap-4">
                    <div className="space-y-1">
                      <p className="text-xs font-semibold uppercase tracking-wider text-success">
                        Course Completed · Certificate Awarded
                      </p>
                      <h3 className="font-display text-base font-bold text-ink">
                        {user?.username || 'Student'} — {selectedCourse.name}
                      </h3>
                      <p className="font-mono text-xs text-ink-muted">
                        Certificate ID: {courseProgress.certificateId}
                      </p>
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      className="px-3 py-1.5 text-xs"
                      onClick={() => window.print()}
                    >
                      Print Certificate
                    </Button>
                  </div>
                )}

                {activeLessonContent && (
                  <Card className="border-brand/40 space-y-3">
                    <div className="flex items-center justify-between">
                      <h4 className="font-display text-base font-semibold text-ink">
                        {activeLessonContent.title}
                      </h4>
                      <Badge tone="brand">{activeLessonContent.type}</Badge>
                    </div>
                    {activeLessonContent.type === 'VIDEO' && activeLessonContent.accessUrl && (
                      <video
                        controls
                        src={activeLessonContent.accessUrl}
                        preload="metadata"
                        className="w-full rounded-lg bg-black max-h-[420px]"
                      />
                    )}
                    {activeLessonContent.textContent && (
                      <p className="text-sm text-ink whitespace-pre-wrap">
                        {activeLessonContent.textContent}
                      </p>
                    )}
                    {activeLessonContent.accessUrl && (
                      <p className="font-mono text-xs text-ink-muted break-all">
                        Media URL: {activeLessonContent.accessUrl}
                      </p>
                    )}
                  </Card>
                )}

                <Card className="space-y-4">
                  <div className="flex items-center justify-between">
                    <h3 className="font-display text-lg font-bold text-ink">Course Content</h3>
                    <span className="font-mono text-xs text-ink-muted">
                      {selectedCourse.modules?.length || 0} modules · {allLessons.length} lessons
                    </span>
                  </div>

                  {selectedCourse.modules?.map((mod) => {
                    const modDuration = (mod.lessons || []).reduce(
                      (s, l) => s + (l.durationMinutes || 0),
                      0,
                    )
                    return (
                      <div
                        key={mod.moduleId}
                        className="rounded-xl border border-outline-variant/60 bg-surface-low overflow-hidden"
                      >
                        <div className="px-4 py-3 bg-surface-container/60 border-b border-outline-variant/50 flex flex-wrap items-center justify-between gap-2">
                          <h4 className="font-display text-sm font-bold text-ink">{mod.title}</h4>
                          <span className="font-mono text-[11px] text-ink-muted">
                            {mod.lessons?.length || 0} lessons · {modDuration}m
                          </span>
                        </div>
                        <div className="p-3 space-y-2">
                          {mod.lessons?.map((lesson) => {
                            const completed = courseProgress?.completedLessonIds?.includes(
                              lesson.lessonId,
                            )
                            return (
                              <div
                                key={lesson.lessonId}
                                className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-surface-lowest px-3.5 py-2.5 border border-outline-variant/40"
                              >
                                <div className="flex flex-wrap items-center gap-2.5">
                                  <Badge tone={lesson.type === 'VIDEO' ? 'brand' : 'neutral'}>
                                    {lesson.type}
                                  </Badge>
                                  <span className="text-sm font-medium text-ink">{lesson.title}</span>
                                  {lesson.preview && <Badge tone="tertiary">Free Preview</Badge>}
                                  <span className="font-mono text-[11px] text-ink-muted">
                                    {lesson.durationMinutes}m
                                  </span>
                                </div>
                                <div className="flex items-center gap-2">
                                  <Button
                                    type="button"
                                    variant="outline"
                                    className="px-2.5 py-1 text-xs"
                                    onClick={() => handleOpenLesson(selectedCourse.courseId, lesson.lessonId)}
                                  >
                                    View
                                  </Button>
                                  <Button
                                    type="button"
                                    variant={completed ? 'ghost' : 'primary'}
                                    className="px-2.5 py-1 text-xs"
                                    onClick={() => handleCompleteLesson(selectedCourse.courseId, lesson.lessonId)}
                                  >
                                    {completed ? 'Completed' : 'Mark Complete'}
                                  </Button>
                                  {isStaff && (
                                    <Button
                                      type="button"
                                      variant="ghost"
                                      className="px-2 py-1 text-xs text-danger"
                                      onClick={() =>
                                        handleDeleteLesson(selectedCourse.courseId, mod.moduleId, lesson.lessonId)
                                      }
                                    >
                                      Delete
                                    </Button>
                                  )}
                                </div>
                              </div>
                            )
                          })}
                          {(!mod.lessons || mod.lessons.length === 0) && (
                            <p className="text-xs text-ink-muted px-1 py-2">
                              No lessons in this module yet.
                            </p>
                          )}
                        </div>
                      </div>
                    )
                  })}
                </Card>

                {/* Course Quizzes Section */}
                <Card className="space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <h3 className="font-display text-sm font-semibold text-ink">Course Quizzes</h3>
                      <p className="text-xs text-ink-muted">
                        Assessments linked to this course.
                      </p>
                    </div>
                    <Link
                      to={`/quizzes?courseId=${encodeURIComponent(selectedCourse.courseId)}`}
                      className="text-xs font-semibold text-brand hover:underline"
                    >
                      Open Course Quizzes →
                    </Link>
                  </div>
                  {courseQuizzes.length > 0 ? (
                    <div className="space-y-2">
                      {courseQuizzes.map((q) => {
                        const passed = courseProgress?.passedQuizIds?.includes(q.quizId)
                        return (
                          <div
                            key={q.quizId}
                            className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-surface-low px-3.5 py-2.5 border border-outline-variant/40"
                          >
                            <div className="flex items-center gap-2.5">
                              <span className="text-sm font-medium text-ink">{q.title}</span>
                              <span className="font-mono text-[11px] text-ink-muted">
                                {q.questionCount} MCQs · {q.durationMinutes}m
                              </span>
                              {passed && <Badge tone="success">Passed</Badge>}
                            </div>
                            <Link
                              to={`/quizzes?courseId=${encodeURIComponent(selectedCourse.courseId)}`}
                              className="rounded-lg border border-outline-variant px-2.5 py-1 text-xs font-semibold text-ink hover:bg-surface-container"
                            >
                              Take Quiz
                            </Link>
                          </div>
                        )
                      })}
                    </div>
                  ) : (
                    <p className="text-xs text-ink-muted">
                      No quizzes linked to this course yet.
                    </p>
                  )}
                </Card>

                {/* Course Notes Section */}
                <CourseNotesPanel
                  courseId={selectedCourse.courseId}
                  courseTitle={selectedCourse.name}
                />

                {/* Course Comments & Doubt Chat */}
                <CourseChatPanel
                  courseId={selectedCourse.courseId}
                  courseTitle={selectedCourse.name}
                />
              </div>

          {isStaff && selectedCourse.modules?.length > 0 && (
            <div className="space-y-6">
              <Card>
                <div className="flex items-center justify-between gap-2">
                  <h2 className="font-display text-lg font-semibold text-ink">Add Lesson</h2>
                  <div className="flex rounded-lg border border-outline-variant/60 p-0.5 bg-surface-low">
                    <button
                      type="button"
                      onClick={() => setLessonType('TEXT')}
                      className={`px-2.5 py-1 text-xs font-semibold rounded-md transition-colors ${
                        lessonType === 'TEXT'
                          ? 'bg-brand-container text-white'
                          : 'text-ink-muted hover:text-ink'
                      }`}
                    >
                      Text
                    </button>
                    <button
                      type="button"
                      onClick={() => setLessonType('VIDEO')}
                      className={`px-2.5 py-1 text-xs font-semibold rounded-md transition-colors ${
                        lessonType === 'VIDEO'
                          ? 'bg-brand-container text-white'
                          : 'text-ink-muted hover:text-ink'
                      }`}
                    >
                      Video
                    </button>
                  </div>
                </div>
                <p className="mt-1 text-xs text-ink-muted">
                  Upload a video lecture or add text notes to any module.
                </p>
                <form onSubmit={handleAddLesson} className="mt-4 space-y-4">
                  {selectedCourse.modules.length > 1 && (
                    <Select
                      label="Target Module"
                      value={targetModuleId}
                      onChange={(e) => setTargetModuleId(e.target.value)}
                    >
                      {selectedCourse.modules.map((m) => (
                        <option key={m.moduleId} value={m.moduleId}>
                          {m.title}
                        </option>
                      ))}
                    </Select>
                  )}
                  <Input
                    label="Lesson Title"
                    placeholder="e.g. Introduction to Limits"
                    value={lessonTitle}
                    onChange={(e) => setLessonTitle(e.target.value)}
                    required
                  />
                  <div className="grid grid-cols-2 gap-3">
                    <Select
                      label="Lesson Type"
                      value={lessonType}
                      onChange={(e) => setLessonType(e.target.value as LessonType)}
                    >
                      <option value="TEXT">TEXT</option>
                      <option value="VIDEO">VIDEO</option>
                    </Select>
                    <Input
                      label="Duration (min)"
                      type="number"
                      min="0"
                      value={lessonDuration}
                      onChange={(e) => setLessonDuration(e.target.value)}
                    />
                  </div>
                  <Input
                    label="Text Content / Notes"
                    placeholder="Lesson notes or summary"
                    value={lessonText}
                    onChange={(e) => setLessonText(e.target.value)}
                  />
                  {lessonType === 'VIDEO' && (
                    <div className="space-y-3 rounded-xl border border-dashed border-brand/50 bg-surface-low p-3.5">
                      <div className="space-y-1.5">
                        <label
                          htmlFor="video-lesson-file"
                          className="block text-xs font-semibold text-ink"
                        >
                          Upload Video File (MP4, WebM, MOV)
                        </label>
                        <input
                          id="video-lesson-file"
                          type="file"
                          accept="video/*"
                          onChange={(e) => setLessonFile(e.target.files?.[0] || null)}
                          className="block w-full text-xs text-ink-muted file:mr-3 file:rounded-lg file:border-0 file:bg-brand-container file:px-3 file:py-1.5 file:text-xs file:font-semibold file:text-white hover:file:opacity-90"
                        />
                        {lessonFile && (
                          <p className="font-mono text-[11px] text-success">
                            Selected: {lessonFile.name} ({(lessonFile.size / (1024 * 1024)).toFixed(2)} MB)
                          </p>
                        )}
                      </div>
                      <Input
                        label="Or External Video URL (optional)"
                        placeholder="https://..."
                        value={lessonVideoUrl}
                        onChange={(e) => setLessonVideoUrl(e.target.value)}
                      />
                    </div>
                  )}
                  <label className="flex items-center gap-2 text-xs font-medium text-ink">
                    <input
                      type="checkbox"
                      checked={lessonPreview}
                      onChange={(e) => setLessonPreview(e.target.checked)}
                    />
                    Allow free preview before enrollment
                  </label>
                  <Button type="submit" className="w-full" disabled={savingLesson}>
                    {savingLesson
                      ? 'Uploading...'
                      : lessonType === 'VIDEO'
                        ? 'Upload & Add Video Lesson'
                        : 'Add Lesson'}
                  </Button>
                </form>
              </Card>

              <Card>
                <h2 className="font-display text-base font-semibold text-ink">Add Module</h2>
                <p className="mt-1 text-xs text-ink-muted">
                  Organize lessons into additional chapters or weeks.
                </p>
                <form onSubmit={handleAddModule} className="mt-4 space-y-3">
                  <Input
                    label="New Module Title"
                    placeholder="e.g. Module 2: Derivatives"
                    value={newModuleTitle}
                    onChange={(e) => setNewModuleTitle(e.target.value)}
                    required
                  />
                  <Button type="submit" variant="outline" className="w-full" disabled={savingModule}>
                    {savingModule ? 'Adding Module...' : 'Add Module'}
                  </Button>
                </form>
              </Card>
            </div>
          )}
            </div>
          </div>
        )
      })()}
    </div>
  )
}
