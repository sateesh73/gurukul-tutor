import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ClassroomStudioPage } from './ClassroomStudioPage'
import { studioApi } from './studioApi'

describe('ClassroomStudioPage', () => {
  it('renders Whiteboard, Live Video, and Code Sandbox tabs', async () => {
    vi.spyOn(studioApi, 'getWhiteboardSession').mockResolvedValue({
      wboUrl: 'http://localhost:8085/boards/gurukul-1-doubt-session?token=t1',
      roomName: 'gurukul-1-doubt-session',
      token: 't1',
      role: 'moderator',
    })
    vi.spyOn(studioApi, 'getVideoSession').mockResolvedValue({
      jitsiUrl: 'https://meet.jit.si/Gurukul-1-doubt-session?jwt=j1',
      roomName: 'Gurukul-1-doubt-session',
      jwt: 'j1',
      displayName: 'ananya',
      moderator: true,
    })
    vi.spyOn(studioApi, 'getLanguages').mockResolvedValue([
      {
        languageId: 62,
        key: 'java',
        name: 'Java (OpenJDK)',
        template: 'System.out.println(42);',
      },
    ])
    const runSpy = vi.spyOn(studioApi, 'runCode').mockResolvedValue({
      status: 'Accepted',
      stdout: '42',
      stderr: '',
      compileOutput: '',
      timeSeconds: '0.12',
      memoryKb: 1024,
      passed: true,
    })

    const user = userEvent.setup()
    render(
      <MemoryRouter>
        <ClassroomStudioPage />
      </MemoryRouter>,
    )

    // 1. Whiteboard tab (native Gurukul React canvas with Undo/Redo)
    expect(await screen.findByLabelText('Collaborative Whiteboard')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Undo' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Redo' })).toBeInTheDocument()
    expect(screen.getByText('Role: moderator')).toBeInTheDocument()

    // 2. Live Video tab (native Gurukul Video Room, no Jitsi branding)
    await user.click(screen.getByRole('button', { name: 'Live Video' }))
    expect(await screen.findByLabelText('Gurukul Live Video Room')).toBeInTheDocument()
    expect(screen.queryByText(/jitsi/i)).not.toBeInTheDocument()

    // 3. Code Sandbox tab
    await user.click(screen.getByRole('button', { name: 'Code Sandbox' }))
    expect(await screen.findByLabelText('Source Code')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /run code/i }))

    await waitFor(() => expect(runSpy).toHaveBeenCalled())
    expect(await screen.findByText('TEST PASSED')).toBeInTheDocument()
  })
})
