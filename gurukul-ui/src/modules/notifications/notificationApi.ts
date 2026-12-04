import { apiClient } from '../../shared/api/apiClient'

export interface NotificationDto {
  notificationId: string
  companyId: number
  recipientUserId: string
  recipientUsername?: string | null
  type: string
  title: string
  message: string
  linkPath: string
  read: boolean
  createdAt: string
}

export interface NotificationInboxDto {
  unreadCount: number
  items: NotificationDto[]
}

export const notificationApi = {
  getInbox: () => apiClient.get<NotificationInboxDto>('/api/v1/notifications'),

  markRead: (notificationId: string) =>
    apiClient.post<NotificationDto>(
      `/api/v1/notifications/${encodeURIComponent(notificationId)}/read`,
      {},
    ),

  markAllRead: () => apiClient.post<void>('/api/v1/notifications/read-all', {}),
}
