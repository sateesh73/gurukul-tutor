import { apiClient } from '../../shared/api/apiClient'
import type { NoteDto } from '../resource/types'
import type {
  CodeLanguageDto,
  CodeRunRequest,
  CodeRunResultDto,
  VideoPeerInfo,
  VideoPollResult,
  VideoSessionDto,
  WhiteboardSessionDto,
  WhiteboardStateDto,
} from './types'

/**
 * Classroom Studio & Course Sandbox API:
 * - Whiteboard & Video: resource-service (/api/v1/studio/**)
 * - Code Execution Sandbox: course-service (/api/v1/courses/sandbox/**)
 */
export const studioApi = {
  getWhiteboardSession: (roomId = 'general') =>
    apiClient.get<WhiteboardSessionDto>(
      `/api/v1/studio/whiteboard?roomId=${encodeURIComponent(roomId)}`,
    ),

  getWhiteboardState: (roomId = 'general') =>
    apiClient.get<WhiteboardStateDto>(
      `/api/v1/studio/whiteboard/state?roomId=${encodeURIComponent(roomId)}`,
    ),

  saveWhiteboardState: (roomId: string, elementsJson: string) =>
    apiClient.put<WhiteboardStateDto>('/api/v1/studio/whiteboard/state', {
      roomId,
      elementsJson,
    }),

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

  joinVideoRoom: (roomName: string, peerId: string) =>
    apiClient.post<{ roomName: string; peerId: string; peers: VideoPeerInfo[] }>(
      '/api/v1/studio/video/join',
      { roomName, peerId },
    ),

  sendVideoSignal: (req: {
    roomName: string
    fromPeerId: string
    toPeerId: string
    type: string
    payload: string
  }) => apiClient.post<void>('/api/v1/studio/video/signal', req),

  pollVideoSignals: (roomName: string, peerId: string) =>
    apiClient.get<VideoPollResult>(
      `/api/v1/studio/video/signals?roomName=${encodeURIComponent(roomName)}&peerId=${encodeURIComponent(peerId)}`,
    ),

  leaveVideoRoom: (roomName: string, peerId: string) =>
    apiClient.post<void>('/api/v1/studio/video/leave', { roomName, peerId }),

  markRecordingAttached: (req: {
    roomName: string
    courseId: string
    lessonId: string
    title: string
  }) => apiClient.post<void>('/api/v1/studio/video/recording-attached', req),

  getLanguages: () =>
    apiClient.get<CodeLanguageDto[]>('/api/v1/courses/sandbox/languages'),

  runCode: (req: CodeRunRequest) =>
    apiClient.post<CodeRunResultDto>('/api/v1/courses/sandbox/run', req),
}
