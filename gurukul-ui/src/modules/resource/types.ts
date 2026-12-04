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
}

export interface UpdateNoteRequest {
  fullPath?: string
  folderPath?: string
  fileName?: string
  content?: string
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
