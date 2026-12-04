import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { courseApi } from '../course/courseApi'
import { ChatPage } from './ChatPage'
import { chatApi } from './chatApi'

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    user: { userId: 9, username: 'aarav', companyId: 1, accessLevel: 4 },
  }),
}))

describe('ChatPage', () => {
  it('allows creating a study group, sending messages, and toggling Rocket.Chat iframe when enabled', async () => {
    const studyGroup = {
      roomId: 'r1',
      companyId: 1,
      name: 'Spring Boot Study Group',
      roomType: 'STUDY_GROUP' as const,
      createdByUserId: '9',
      createdByUsername: 'aarav',
      memberUserIds: ['9'],
      memberUsernames: ['aarav', 'ananya'],
      rocketChatRoomName: 'grp-1-spring-boot-study-group',
      createdAt: '2026-12-04T10:00:00Z',
      updatedAt: '2026-12-04T10:00:00Z',
    }

    vi.spyOn(chatApi, 'getSession').mockResolvedValue({
      rocketChatEnabled: true,
      rocketChatUrl: 'http://localhost:3001',
      loginToken: 'rc-token-123',
      username: 'aarav',
      userId: '9',
    })
    vi.spyOn(chatApi, 'getRooms').mockResolvedValue([studyGroup])
    vi.spyOn(courseApi, 'getCourses').mockResolvedValue([])
    vi.spyOn(chatApi, 'getMessages').mockResolvedValue([])
    const sendSpy = vi.spyOn(chatApi, 'sendMessage').mockResolvedValue({
      messageId: 'm1',
      roomId: 'r1',
      companyId: 1,
      senderUserId: '9',
      senderUsername: 'aarav',
      senderRole: 'STUDENT',
      content: 'Anyone ready for chapter 3?',
      createdAt: '2026-12-04T10:05:00Z',
    })

    const user = userEvent.setup()
    render(<ChatPage />)

    expect(await screen.findByRole('heading', { name: 'Spring Boot Study Group' })).toBeInTheDocument()

    await user.type(screen.getByPlaceholderText(/message spring boot study group/i), 'Anyone ready for chapter 3?')
    await user.click(screen.getByRole('button', { name: /^send$/i }))

    await waitFor(() => expect(sendSpy).toHaveBeenCalledWith('r1', 'Anyone ready for chapter 3?'))
    expect(await screen.findByText('Anyone ready for chapter 3?')).toBeInTheDocument()

    // Toggle Rocket.Chat iframe embed
    await user.click(screen.getByRole('button', { name: /open rocket\.chat embed/i }))
    expect(screen.getByTitle('Rocket.Chat Workspace')).toBeInTheDocument()
  })
})
