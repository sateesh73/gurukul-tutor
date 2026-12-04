import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { authApi } from './authApi'
import { CompanyAdminDashboardPage } from './CompanyAdminDashboardPage'

vi.mock('./AuthContext', () => ({
  useAuth: () => ({
    user: {
      userId: 10,
      sub: 'sub-10',
      username: 'admin_oxford',
      email: 'admin@oxford.edu',
      companyId: 2,
      roles: ['ADMIN'],
      access: 'ADMIN',
      accessLevel: 1,
      isGurukulAdmin: false,
      isCompanyAdmin: true,
    },
  }),
}))

describe('CompanyAdminDashboardPage', () => {
  it('loads company members and invites, edits, and removes a member', async () => {
    vi.spyOn(authApi, 'getCompanies').mockResolvedValue([
      { companyId: 2, name: 'Oxford Academy', code: 'OXFORD' },
    ])
    vi.spyOn(authApi, 'getUsersByCompany').mockResolvedValue([
      { userId: 11, username: 'ananya', email: 'ananya@oxford.edu', companyId: 2, access: 'TEACHER', enabled: true },
    ])
    const createUserSpy = vi.spyOn(authApi, 'createUser').mockResolvedValue({
      userId: 12,
      username: 'rohit',
      email: 'rohit@oxford.edu',
      companyId: 2,
      access: 'STUDENT',
      enabled: true,
    })
    const updateUserSpy = vi.spyOn(authApi, 'updateUser').mockResolvedValue({
      userId: 11,
      username: 'ananya',
      email: 'ananya@oxford.edu',
      companyId: 2,
      access: 'ASSOCIATE',
      enabled: true,
    })
    const deleteUserSpy = vi.spyOn(authApi, 'deleteUser').mockResolvedValue(undefined)

    const user = userEvent.setup()
    render(<CompanyAdminDashboardPage />)

    expect(await screen.findByText('ananya')).toBeInTheDocument()

    // Edit member with optional password left blank
    await user.click(screen.getByRole('button', { name: 'Edit' }))
    expect(screen.getByText('Edit Member #11')).toBeInTheDocument()
    expect(screen.getByPlaceholderText('Leave blank to keep current password')).toBeInTheDocument()
    await user.click(screen.getByLabelText(/access role/i))
    await user.click(screen.getByRole('option', { name: /associate \(level 2\)/i }))
    await user.click(screen.getByRole('button', { name: /update member/i }))

    await waitFor(() => {
      expect(updateUserSpy).toHaveBeenCalledWith(11, {
        username: 'ananya',
        email: 'ananya@oxford.edu',
        companyId: 2,
        access: 'ASSOCIATE',
      })
    })

    // Edit member with an explicit new password
    await user.click(screen.getByRole('button', { name: 'Edit' }))
    await user.type(screen.getByLabelText(/new password \(optional\)/i), 'newpass99')
    await user.click(screen.getByRole('button', { name: /update member/i }))

    await waitFor(() => {
      expect(updateUserSpy).toHaveBeenCalledWith(11, {
        username: 'ananya',
        email: 'ananya@oxford.edu',
        password: 'newpass99',
        companyId: 2,
        access: 'TEACHER',
      })
    })

    await user.type(screen.getByLabelText(/username/i), 'rohit')
    await user.type(screen.getByLabelText(/email/i), 'rohit@oxford.edu')
    await user.type(screen.getByLabelText(/temporary password/i), 'pass123')
    await user.click(screen.getByLabelText(/access role/i))
    await user.click(screen.getByRole('option', { name: /student \(level 4\)/i }))
    await user.click(screen.getByRole('button', { name: /invite user/i }))

    await waitFor(() => {
      expect(createUserSpy).toHaveBeenCalledWith({
        username: 'rohit',
        email: 'rohit@oxford.edu',
        password: 'pass123',
        companyId: 2,
        access: 'STUDENT',
      })
    })

    await user.click(screen.getByRole('button', { name: 'Remove' }))
    await waitFor(() => {
      expect(deleteUserSpy).toHaveBeenCalledWith(11)
    })
  })
})
