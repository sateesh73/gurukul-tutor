export type ChatRoomType = 'COURSE_DISCUSSION' | 'STUDY_GROUP' | 'DIRECT'

export interface ChatRoomDto {
  roomId: string
  companyId: number
  name: string
  roomType: ChatRoomType
  courseId?: string | null
  courseTitle?: string | null
  createdByUserId: string
  createdByUsername: string
  memberUserIds: string[]
  memberUsernames: string[]
  rocketChatRoomId?: string | null
  rocketChatRoomName?: string | null
  createdAt: string
  updatedAt: string
}

export interface ChatMessageDto {
  messageId: string
  roomId: string
  companyId: number
  senderUserId: string
  senderUsername: string
  senderRole: string
  content: string
  courseId?: string | null
  createdAt: string
}

export interface ChatSessionDto {
  rocketChatEnabled: boolean
  rocketChatUrl: string
  loginToken?: string | null
  username: string
  userId: string
}

export interface CreateChatRoomRequest {
  name: string
  roomType?: ChatRoomType
  courseId?: string
  courseTitle?: string
  memberUsernames?: string[]
}
