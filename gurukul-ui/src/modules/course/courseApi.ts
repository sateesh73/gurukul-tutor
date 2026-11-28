import { apiClient } from '../../shared/api/apiClient'
import type { SubscriptionPackage } from '../subscription/types'
import type {
  CourseDto,
  CourseStatus,
  CreateCourseRequest,
  EnrollmentProgressDto,
  LessonContentDto,
  LessonDto,
  UpsertLessonRequest,
} from './types'

/**
 * Course & Curriculum microservice API module (course-service :8041).
 */
export const courseApi = {
  // --- Courses ---
  getCourses: (params?: { subscriptionPackage?: SubscriptionPackage; batchId?: string }) => {
    const query = new URLSearchParams()
    if (params?.subscriptionPackage) {
      query.set('subscriptionPackage', params.subscriptionPackage)
    }
    if (params?.batchId) {
      query.set('batchId', params.batchId)
    }
    const qs = query.toString()
    return apiClient.get<CourseDto[]>(`/api/v1/courses${qs ? `?${qs}` : ''}`)
  },

  getCourseById: (courseId: string) =>
    apiClient.get<CourseDto>(`/api/v1/courses/${encodeURIComponent(courseId)}`),

  createCourse: (req: CreateCourseRequest) =>
    apiClient.post<CourseDto>('/api/v1/courses', req),

  updateCourse: (courseId: string, req: CreateCourseRequest) =>
    apiClient.put<CourseDto>(`/api/v1/courses/${encodeURIComponent(courseId)}`, req),

  updateCourseStatus: (courseId: string, status: CourseStatus) =>
    apiClient.patch<CourseDto>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/status?status=${status}`,
    ),

  deleteCourse: (courseId: string) =>
    apiClient.delete<void>(`/api/v1/courses/${encodeURIComponent(courseId)}`),

  // --- Lessons ---
  getLessons: (courseId: string, moduleId: string) =>
    apiClient.get<LessonDto[]>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/modules/${encodeURIComponent(moduleId)}/lessons`,
    ),

  addLesson: (courseId: string, moduleId: string, req: UpsertLessonRequest) =>
    apiClient.post<LessonDto>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/modules/${encodeURIComponent(moduleId)}/lessons`,
      req,
    ),

  uploadVideoLesson: (
    courseId: string,
    moduleId: string,
    data: {
      file: File
      title: string
      durationMinutes?: number
      preview?: boolean
      textContent?: string
    },
  ) => {
    const formData = new FormData()
    formData.append('file', data.file)
    formData.append('title', data.title)
    formData.append('durationMinutes', String(data.durationMinutes ?? 0))
    formData.append('preview', String(Boolean(data.preview)))
    if (data.textContent) {
      formData.append('textContent', data.textContent)
    }
    return apiClient.post<LessonDto>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/modules/${encodeURIComponent(moduleId)}/lessons/upload`,
      formData,
    )
  },

  updateLesson: (
    courseId: string,
    moduleId: string,
    lessonId: string,
    req: UpsertLessonRequest,
  ) =>
    apiClient.put<LessonDto>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/modules/${encodeURIComponent(moduleId)}/lessons/${encodeURIComponent(lessonId)}`,
      req,
    ),

  deleteLesson: (courseId: string, moduleId: string, lessonId: string) =>
    apiClient.delete<void>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/modules/${encodeURIComponent(moduleId)}/lessons/${encodeURIComponent(lessonId)}`,
    ),

  getLessonContent: (courseId: string, lessonId: string) =>
    apiClient.get<LessonContentDto>(
      `/api/v1/courses/${encodeURIComponent(courseId)}/lessons/${encodeURIComponent(lessonId)}/content`,
    ),

  // --- Progress ---
  completeLesson: (courseId: string, lessonId: string) =>
    apiClient.post<EnrollmentProgressDto>(
      `/api/v1/progress/courses/${encodeURIComponent(courseId)}/lessons/${encodeURIComponent(lessonId)}/complete`,
    ),

  getCourseProgress: (courseId: string) =>
    apiClient.get<EnrollmentProgressDto>(
      `/api/v1/progress/courses/${encodeURIComponent(courseId)}`,
    ),

  getMyProgress: () => apiClient.get<EnrollmentProgressDto[]>('/api/v1/progress/me'),
}
