import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { authApi } from '../../modules/auth/authApi'
import { ThemeProvider } from '../theme/ThemeProvider'
import { DashboardLayout } from './DashboardLayout'

const mockUseAuth = vi.fn()
const mockSwitchCompany = vi.fn()
const mockSwitchAccess = vi.fn()

vi.mock('../../modules/auth/AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

describe('DashboardLayout company and access context switchers', () => {
  it('renders searchable company & access dropdowns for Gurukul Admin and switches both', async () => {
    mockSwitchCompany.mockResolvedValue(undefined)
    mockSwitchAccess.mockResolvedValue(undefined)
    mockUseAuth.mockReturnValue({
      user: {
        userId: 1,
        username: 'sateesh',
        companyId: 1,
        homeCompanyId: 1,
        access: 'ADMIN',
        homeAccess: 'ADMIN',
        accessLevel: 1,
        isGurukulAdmin: true,
        isCompanyAdmin: false,
        canSwitchContext: true,
        isContextSwitched: false,
      },
      logout: vi.fn(),
      switchCompany: mockSwitchCompany,
      switchAccess: mockSwitchAccess,
    })

    vi.spyOn(authApi, 'getCompaniesForSwitcher').mockResolvedValue([
      { companyId: 1, name: 'Gurukul', code: 'GURUKUL' },
      { companyId: 2, name: 'Nalanda Academy', code: 'NALANDA' },
    ])

    const user = userEvent.setup()
    render(
      <ThemeProvider>
        <MemoryRouter initialEntries={['/admin/dashboard']}>
          <Routes>
            <Route element={<DashboardLayout />}>
              <Route path="/admin/dashboard" element={<div>Admin View</div>} />
              <Route path="/company/dashboard" element={<div>Company View</div>} />
              <Route path="/courses" element={<div>Courses View</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    )

    // 1. Open Company searchable dropdown, search "Nalanda", and select it
    const companyTrigger = await screen.findByLabelText('Switch Company Context')
    await user.click(companyTrigger)
    const companySearch = screen.getByPlaceholderText('Search company...')
    await user.type(companySearch, 'Nalanda')
    await user.click(screen.getByRole('option', { name: /Nalanda Academy/i }))

    await waitFor(() => {
      expect(mockSwitchCompany).toHaveBeenCalledWith(2)
    })
    expect(await screen.findByText('Company View')).toBeInTheDocument()

    // 2. Click user pill (Switch Access Level) — no search box and no TEMP option
    const accessTrigger = screen.getByLabelText('Switch Access Level')
    await user.click(accessTrigger)
    expect(screen.queryByPlaceholderText('Search access...')).not.toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /Temp/i })).not.toBeInTheDocument()
    await user.click(screen.getByRole('option', { name: /Teacher/i }))

    await waitFor(() => {
      expect(mockSwitchAccess).toHaveBeenCalledWith('TEACHER')
    })
    expect(await screen.findByText('Courses View')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /sign out/i })).toBeInTheDocument()
  })

  it('hides company and access dropdowns for regular Company Admin', () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 10,
        username: 'nalanda_admin',
        companyId: 2,
        homeCompanyId: 2,
        access: 'ADMIN',
        homeAccess: 'ADMIN',
        accessLevel: 1,
        isGurukulAdmin: false,
        isCompanyAdmin: true,
        canSwitchContext: false,
        isContextSwitched: false,
      },
      logout: vi.fn(),
      switchCompany: mockSwitchCompany,
      switchAccess: mockSwitchAccess,
    })

    render(
      <ThemeProvider>
        <MemoryRouter initialEntries={['/company/dashboard']}>
          <Routes>
            <Route element={<DashboardLayout />}>
              <Route path="/company/dashboard" element={<div>Company View</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    )

    expect(screen.queryByLabelText('Switch Company Context')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Switch Access Level')).not.toBeInTheDocument()
  })

  it('opens mobile right-side drawer via hamburger icon with inline company & access dropdowns', async () => {
    mockSwitchCompany.mockResolvedValue(undefined)
    mockSwitchAccess.mockResolvedValue(undefined)
    mockUseAuth.mockReturnValue({
      user: {
        userId: 1,
        username: 'sateesh',
        companyId: 1,
        homeCompanyId: 1,
        access: 'ADMIN',
        homeAccess: 'ADMIN',
        accessLevel: 1,
        isGurukulAdmin: true,
        isCompanyAdmin: false,
        canSwitchContext: true,
        isContextSwitched: false,
      },
      logout: vi.fn(),
      switchCompany: mockSwitchCompany,
      switchAccess: mockSwitchAccess,
    })

    vi.spyOn(authApi, 'getCompaniesForSwitcher').mockResolvedValue([
      { companyId: 1, name: 'Gurukul', code: 'GURUKUL' },
      { companyId: 2, name: 'Nalanda Academy', code: 'NALANDA' },
    ])

    const user = userEvent.setup()
    render(
      <ThemeProvider>
        <MemoryRouter initialEntries={['/admin/dashboard']}>
          <Routes>
            <Route element={<DashboardLayout />}>
              <Route path="/admin/dashboard" element={<div>Admin View</div>} />
              <Route path="/company/dashboard" element={<div>Company View</div>} />
              <Route path="/courses" element={<div>Courses View</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </ThemeProvider>,
    )

    // Hamburger button replaces the old "Menu" text button
    expect(screen.queryByRole('button', { name: 'Menu' })).not.toBeInTheDocument()
    const hamburger = screen.getByRole('button', { name: 'Open navigation menu' })
    await user.click(hamburger)

    // Mobile drawer is visible with inline company & access dropdowns
    expect(screen.getByLabelText('Mobile Navigation')).toBeInTheDocument()
    const mobileCompanyTrigger = await screen.findByLabelText('Mobile Switch Company Context')
    await user.click(mobileCompanyTrigger)
    await user.click(screen.getByRole('option', { name: /Nalanda Academy/i }))

    await waitFor(() => {
      expect(mockSwitchCompany).toHaveBeenCalledWith(2)
    })

    // Re-open drawer and test inline access switcher
    await user.click(screen.getByRole('button', { name: 'Open navigation menu' }))
    const mobileAccessTrigger = screen.getByLabelText('Mobile Switch Access Level')
    await user.click(mobileAccessTrigger)
    await user.click(screen.getByRole('option', { name: /Teacher/i }))

    await waitFor(() => {
      expect(mockSwitchAccess).toHaveBeenCalledWith('TEACHER')
    })
  })
})
