import { apiClient } from '../../shared/api/apiClient'
import type { NoteDto } from '../resource/types'
import type {
  CodeLanguageDto,
  CodeRunRequest,
  CodeRunResultDto,
  VideoSessionDto,
  WhiteboardSessionDto,
} from './types'

/**
 * Classroom Studio & Course Sandbox API:
 * - Whiteboard & Video JWTs: resource-service (/api/v1/studio/**)
 * - Code Execution Sandbox: course-service (/api/v1/courses/sandbox/**)
 */
export const studioApi = {
  getWhiteboardSession: (roomId = 'general') =>
    apiClient.get<WhiteboardSessionDto>(
      `/api/v1/studio/whiteboard?roomId=${encodeURIComponent(roomId)}`,
    ),

  saveWhiteboardToNote: (req: {
    roomId: string
    courseId?: string
    courseTitle?: string
    summary?: string
  }) => apiClient.post<NoteDto>('/api/v1/studio/whiteboard/save-to-note', req),

  getVideoSession: (roomName = 'study-room') =>
    apiClient.get<VideoSessionDto>(
      `/api/v1/studio/video?roomName=${encodeURIComponent(roomName)}`,
    ),

  getLanguages: () =>
    apiClient.get<CodeLanguageDto[]>('/api/v1/courses/sandbox/languages'),

  runCode: (req: CodeRunRequest) =>
    apiClient.post<CodeRunResultDto>('/api/v1/courses/sandbox/run', req),
}
