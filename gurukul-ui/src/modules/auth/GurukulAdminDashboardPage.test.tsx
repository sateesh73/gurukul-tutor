import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { authApi } from './authApi'
import { GurukulAdminDashboardPage } from './GurukulAdminDashboardPage'

describe('GurukulAdminDashboardPage', () => {
  it('loads companies and users and supports registering, editing, and deleting a company', async () => {
    const getCompaniesSpy = vi.spyOn(authApi, 'getCompanies').mockResolvedValue([
      { companyId: 1, name: 'Gurukul Platform', code: 'GURUKUL' },
      { companyId: 2, name: 'Oxford Academy', code: 'OXFORD' },
    ])
    vi.spyOn(authApi, 'getUsers').mockResolvedValue([
      { userId: 1, username: 'sateesh', email: 'sateesh@gurukul.com', companyId: 1, access: 'ADMIN', enabled: true },
    ])
    const createCompanySpy = vi.spyOn(authApi, 'createCompany').mockResolvedValue({
      companyId: 3,
      name: 'MIT Prep',
      code: 'MIT',
    })
    const updateCompanySpy = vi.spyOn(authApi, 'updateCompany').mockResolvedValue({
      companyId: 2,
      name: 'Oxford Updated',
      code: 'OXFORD',
    })
    const deleteCompanySpy = vi.spyOn(authApi, 'deleteCompany').mockResolvedValue(undefined)

    const user = userEvent.setup()
    render(<GurukulAdminDashboardPage />)

    expect(await screen.findByText('Oxford Academy')).toBeInTheDocument()
    expect(screen.getByText('sateesh')).toBeInTheDocument()

    // Register a company
    await user.type(screen.getByLabelText(/institution name/i), 'MIT Prep')
    await user.type(screen.getByLabelText(/company code/i), 'mit')
    await user.click(screen.getByRole('button', { name: /register company/i }))

    await waitFor(() => {
      expect(createCompanySpy).toHaveBeenCalledWith({ name: 'MIT Prep', code: 'MIT' })
    })

    // Edit company #2
    const editButtons = screen.getAllByRole('button', { name: 'Edit' })
    await user.click(editButtons[1])
    expect(screen.getByText('Edit Company #2')).toBeInTheDocument()
    const nameInput = screen.getByLabelText(/institution name/i)
    await user.clear(nameInput)
    await user.type(nameInput, 'Oxford Updated')
    await user.click(screen.getByRole('button', { name: /update company/i }))

    await waitFor(() => {
      expect(updateCompanySpy).toHaveBeenCalledWith(2, { name: 'Oxford Updated', code: 'OXFORD' })
    })

    // Delete company #2 (company #1 has no delete button)
    const deleteButtons = screen.getAllByRole('button', { name: 'Delete' })
    await user.click(deleteButtons[0])

    await waitFor(() => {
      expect(deleteCompanySpy).toHaveBeenCalledWith(2)
    })
    expect(getCompaniesSpy).toHaveBeenCalled()
  })
})
