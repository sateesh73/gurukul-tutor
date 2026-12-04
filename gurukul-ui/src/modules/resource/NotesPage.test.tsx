import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { NotesPage } from './NotesPage'
import { notesApi } from './notesApi'

describe('NotesPage', () => {
  it('allows creating folders and saving notes with folder path and file name without package dropdown', async () => {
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
    expect(screen.queryByLabelText(/package filter/i)).not.toBeInTheDocument()
    expect(screen.queryByLabelText(/subscription package/i)).not.toBeInTheDocument()

    // Create folder
    await user.click(screen.getByRole('button', { name: /\+ new folder/i }))
    await user.type(screen.getByLabelText(/folder path/i, { selector: 'input' }), 'online/java')
    await user.click(screen.getByRole('button', { name: /^create$/i }))

    await waitFor(() => {
      expect(createFolderSpy).toHaveBeenCalledWith({ folderPath: 'online/java' })
    })

    // Create note inside folder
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
