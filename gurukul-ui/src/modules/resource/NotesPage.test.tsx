import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { NotesPage } from './NotesPage'
import { notesApi } from './notesApi'

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    user: { userId: 'u1', username: 'aarav', roles: ['STUDENT'], companyId: 1 },
  }),
}))

describe('NotesPage', () => {
  it('supports VS Code explorer collapse, editor minimise/maximise, folder creation, and saving notes', async () => {
    const folder = {
      folderId: 'f1',
      companyId: 1,
      userId: 'u1',
      folderPath: 'online/java',
    }
    const createdNote = {
      noteId: 'n1',
      companyId: 1,
      userId: 'u1',
      fullPath: 'online/java/springboot.md',
      folderPath: 'online/java',
      fileName: 'springboot.md',
      content: '<h2>Spring Boot</h2>',
    }

    vi.spyOn(notesApi, 'getNotes').mockResolvedValue([createdNote])
    vi.spyOn(notesApi, 'getFolders').mockResolvedValue([folder])
    const createFolderSpy = vi.spyOn(notesApi, 'createFolder').mockResolvedValue(folder)
    const createNoteSpy = vi.spyOn(notesApi, 'createNote').mockResolvedValue(createdNote)

    const user = userEvent.setup()
    render(<NotesPage />)

    expect(await screen.findByText('springboot.md')).toBeInTheDocument()

    // Collapse & expand explorer
    await user.click(screen.getByTitle('Minimise Explorer'))
    expect(screen.getByTitle('Expand Explorer')).toBeInTheDocument()
    await user.click(screen.getByTitle('Expand Explorer'))

    // Minimise & restore editor
    await user.click(screen.getByTitle('Minimise Editor'))
    expect(screen.queryByLabelText(/file name/i)).not.toBeInTheDocument()
    await user.click(screen.getByTitle('Restore Editor'))
    expect(screen.getByLabelText(/file name/i)).toBeInTheDocument()

    // Create folder in Explorer
    await user.click(screen.getByTitle('New Folder'))
    await user.type(screen.getByLabelText('New Folder Path'), 'online/java')
    await user.click(screen.getByRole('button', { name: /^create$/i }))

    await waitFor(() => {
      expect(createFolderSpy).toHaveBeenCalledWith({ folderPath: 'online/java' })
    })

    // Save note
    await user.type(screen.getByLabelText(/file name/i), 'springboot.md')
    await user.click(screen.getByRole('button', { name: /save note/i }))

    await waitFor(() => {
      expect(createNoteSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          folderPath: 'online/java',
          fileName: 'springboot.md',
        }),
      )
    })
  })
})
