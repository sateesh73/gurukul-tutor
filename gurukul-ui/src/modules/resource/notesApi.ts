import { apiClient } from '../../shared/api/apiClient'
import type {
  CourseMaterialDto,
  CreateNoteFolderRequest,
  CreateNoteRequest,
  NoteDto,
  NoteFolderDto,
  RenameNoteFolderRequest,
  SearchResponseDto,
  UpdateNoteRequest,
} from './types'

/**
 * User Notes & Folders API (resource-service :8044 via gatway-service :8080).
 */
export const notesApi = {
  getNotes: (params?: { courseId?: string; folderPath?: string }) => {
    const query = new URLSearchParams()
    if (params?.courseId) query.set('courseId', params.courseId)
    if (params?.folderPath) query.set('folderPath', params.folderPath)
    const qs = query.toString()
    return apiClient.get<NoteDto[]>(`/api/v1/notes${qs ? `?${qs}` : ''}`)
  },

  getNoteById: (noteId: string) =>
    apiClient.get<NoteDto>(`/api/v1/notes/${encodeURIComponent(noteId)}`),

  createNote: (req: CreateNoteRequest) =>
    apiClient.post<NoteDto>('/api/v1/notes', req),

  updateNote: (noteId: string, req: UpdateNoteRequest) =>
    apiClient.put<NoteDto>(`/api/v1/notes/${encodeURIComponent(noteId)}`, req),

  deleteNote: (noteId: string) =>
    apiClient.delete<void>(`/api/v1/notes/${encodeURIComponent(noteId)}`),

  getFolders: () =>
    apiClient.get<NoteFolderDto[]>('/api/v1/notes/folders'),

  createFolder: (req: CreateNoteFolderRequest) =>
    apiClient.post<NoteFolderDto>('/api/v1/notes/folders', req),

  renameFolder: (req: RenameNoteFolderRequest) =>
    apiClient.put<NoteFolderDto[]>('/api/v1/notes/folders', req),

  deleteFolder: (folderPath: string) =>
    apiClient.delete<void>(`/api/v1/notes/folders?folderPath=${encodeURIComponent(folderPath)}`),

  getMaterials: (courseId?: string) => {
    const qs = courseId ? `?courseId=${encodeURIComponent(courseId)}` : ''
    return apiClient.get<CourseMaterialDto[]>(`/api/v1/notes/materials${qs}`)
  },

  uploadMaterial: (data: {
    courseId: string
    courseTitle?: string
    title?: string
    description?: string
    file: File
  }) => {
    const formData = new FormData()
    formData.append('courseId', data.courseId)
    if (data.courseTitle) formData.append('courseTitle', data.courseTitle)
    if (data.title) formData.append('title', data.title)
    if (data.description) formData.append('description', data.description)
    formData.append('file', data.file)
    return apiClient.post<CourseMaterialDto>('/api/v1/notes/materials', formData)
  },

  downloadMaterial: (materialId: string) =>
    apiClient.downloadBlob(`/api/v1/notes/materials/${encodeURIComponent(materialId)}/download`),

  deleteMaterial: (materialId: string) =>
    apiClient.delete<void>(`/api/v1/notes/materials/${encodeURIComponent(materialId)}`),

  search: (q: string, courseId?: string) => {
    const query = new URLSearchParams({ q })
    if (courseId) query.set('courseId', courseId)
    return apiClient.get<SearchResponseDto>(`/api/v1/search?${query.toString()}`)
  },
}
