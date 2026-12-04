import type { SubscriptionPackage } from '../subscription/types'

export type ToolType = 'NOTES' | 'ATTENDANCE_SHEET' | 'WORKSHEET' | 'GUIDE' | 'TEMPLATE'

export interface ResourceToolDto {
  resourceId: string
  companyId: number
  title: string
  description?: string
  toolType: ToolType
  productCode: string
  subscriptionPackage: SubscriptionPackage
  targetAudience: string
  price: number
  sellable: boolean
  payload: Record<string, unknown>
  createdBy?: string
  createdAt?: string
  updatedAt?: string
}

export interface UpsertResourceToolRequest {
  title: string
  description?: string
  toolType: ToolType
  productCode?: string
  subscriptionPackage?: SubscriptionPackage
  targetAudience?: string
  price?: number
  sellable?: boolean
  payload?: Record<string, unknown>
}

export type NoteVisibility = 'PERSONAL' | 'PUBLIC'

export interface NoteDto {
  noteId: string
  companyId: number
  userId: string
  username?: string
  fullPath: string
  folderPath: string
  fileName: string
  content: string
  courseId?: string | null
  courseTitle?: string | null
  visibility?: NoteVisibility
  createdAt?: string
  updatedAt?: string
}

export interface NoteFolderDto {
  folderId: string
  companyId: number
  userId: string
  folderPath: string
  courseId?: string | null
  courseTitle?: string | null
  createdAt?: string
  updatedAt?: string
}

export interface CreateNoteRequest {
  fullPath?: string
  folderPath?: string
  fileName?: string
  content?: string
  courseId?: string
  courseTitle?: string
  visibility?: NoteVisibility
}

export interface UpdateNoteRequest {
  fullPath?: string
  folderPath?: string
  fileName?: string
  content?: string
  visibility?: NoteVisibility
}

export interface CreateNoteFolderRequest {
  folderPath: string
  courseId?: string
  courseTitle?: string
}

export interface RenameNoteFolderRequest {
  oldPath: string
  newPath: string
}

export interface CourseMaterialDto {
  materialId: string
  companyId: number
  courseId: string
  courseTitle?: string | null
  title: string
  description?: string | null
  fileName: string
  contentType: string
  fileSize: number
  uploadedByUserId: string
  uploadedByUsername: string
  createdAt: string
}

export interface SearchHitDto {
  id: string
  type: 'MATERIAL' | 'NOTE' | 'CHAT'
  title: string
  subtitle: string
  snippet: string
  courseId: string
  courseTitle: string
}

export interface SearchResponseDto {
  query: string
  engine: string
  hits: SearchHitDto[]
}
