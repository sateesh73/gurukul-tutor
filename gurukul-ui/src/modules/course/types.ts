import type { SubscriptionPackage } from '../subscription/types'

export type CourseStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'

export type LessonType = 'TEXT' | 'VIDEO'

export interface LessonDto {
  lessonId: string
  title: string
  type: LessonType
  durationMinutes: number
  preview: boolean
  textContent?: string
  videoUrl?: string
  contentType?: string
  fileSizeBytes?: number
}

export interface CourseModuleDto {
  moduleId: string
  title: string
  orderIndex: number
  lessons: LessonDto[]
}

export interface CourseDto {
  courseId: string
  companyId: number
  name: string
  description?: string
  price: number
  subscriptionPackage: SubscriptionPackage
  status: CourseStatus
  category?: string
  targetGroup?: string
  tags?: string[]
  batchIds?: string[]
  instructorIds?: string[]
  modules: CourseModuleDto[]
  createdAt?: string
  updatedAt?: string
}

export interface CreateCourseRequest {
  name: string
  description?: string
  price: number
  subscriptionPackage?: SubscriptionPackage
  status?: CourseStatus
  category?: string
  targetGroup?: string
  tags?: string[]
  batchIds?: string[]
  modules?: CourseModuleDto[]
}

export interface UpsertLessonRequest {
  lessonId?: string
  title: string
  type: LessonType
  durationMinutes: number
  preview: boolean
  textContent?: string
  videoUrl?: string
}

export interface LessonContentDto {
  courseId: string
  lessonId: string
  title: string
  type: LessonType
  preview: boolean
  textContent?: string
  accessUrl: string
  expiresAt: string
}

export interface EnrollmentProgressDto {
  progressId: string
  userId: string
  companyId: number
  courseId: string
  completedLessonIds: string[]
  passedQuizIds?: string[]
  totalLessons: number
  progressPercent: number
  completed: boolean
  certificateId?: string
  lastAccessedAt?: string
  completedAt?: string
}
