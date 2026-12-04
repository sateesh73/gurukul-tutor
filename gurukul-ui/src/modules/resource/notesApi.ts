import { apiClient } from '../../shared/api/apiClient'
import type {
  CreateNoteFolderRequest,
  CreateNoteRequest,
  NoteDto,
  NoteFolderDto,
  RenameNoteFolderRequest,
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
}
