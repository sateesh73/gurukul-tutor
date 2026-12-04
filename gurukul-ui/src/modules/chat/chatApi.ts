import { apiClient } from '../../shared/api/apiClient'
import type { ChatMessageDto, ChatRoomDto, ChatSessionDto, CreateChatRoomRequest } from './types'

/**
 * Chat, Course Discussions & Rocket.Chat SSO API (resource-service :8044 via gatway-service :8080).
 */
export const chatApi = {
  getSession: () => apiClient.get<ChatSessionDto>('/api/v1/chat/session'),

  getRooms: () => apiClient.get<ChatRoomDto[]>('/api/v1/chat/rooms'),

  createRoom: (req: CreateChatRoomRequest) =>
    apiClient.post<ChatRoomDto>('/api/v1/chat/rooms', req),

  getOrCreateCourseRoom: (courseId: string, courseTitle?: string) => {
    const query = new URLSearchParams({ courseId })
    if (courseTitle) query.set('courseTitle', courseTitle)
    return apiClient.post<ChatRoomDto>(`/api/v1/chat/rooms/course?${query.toString()}`, {})
  },

  joinRoom: (roomId: string) =>
    apiClient.post<ChatRoomDto>(`/api/v1/chat/rooms/${encodeURIComponent(roomId)}/join`, {}),

  getMessages: (roomId: string) =>
    apiClient.get<ChatMessageDto[]>(`/api/v1/chat/rooms/${encodeURIComponent(roomId)}/messages`),

  sendMessage: (roomId: string, content: string) =>
    apiClient.post<ChatMessageDto>(`/api/v1/chat/rooms/${encodeURIComponent(roomId)}/messages`, {
      content,
    }),
}
