import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../shared/api/apiClient'
import { ThemeProvider } from '../../shared/theme/ThemeProvider'
import { LoginPage } from './LoginPage'

const mockLogin = vi.fn()
const mockUseAuth = vi.fn()

vi.mock('./AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

function renderLogin() {
  return render(
    <ThemeProvider>
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/admin/dashboard" element={<div>Admin Dashboard</div>} />
          <Route path="/company/dashboard" element={<div>Company Dashboard</div>} />
          <Route path="/courses" element={<div>Courses Home</div>} />
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  )
}

describe('LoginPage', () => {
  it('renders clean educational copy without Keycloak or realm internals', () => {
    mockUseAuth.mockReturnValue({
      login: mockLogin,
      loading: false,
      user: null,
    })
    renderLogin()

    expect(screen.getByRole('heading', { name: 'Sign In' })).toBeInTheDocument()
    expect(screen.queryByText(/keycloak/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/realm/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/oidc/i)).not.toBeInTheDocument()
  })

  it('submits username and password and displays ApiError message on failure', async () => {
    mockLogin.mockRejectedValueOnce(new ApiError(401, 'invalid_grant', 'Invalid user credentials'))
    mockUseAuth.mockReturnValue({
      login: mockLogin,
      loading: false,
      user: null,
    })

    const user = userEvent.setup()
    renderLogin()

    await user.type(screen.getByLabelText(/username/i), 'sateesh')
    await user.type(screen.getByLabelText(/password/i), 'wrong')
    await user.click(screen.getByRole('button', { name: /sign in/i }))

    expect(mockLogin).toHaveBeenCalledWith('sateesh', 'wrong')
    expect(await screen.findByText('Invalid user credentials')).toBeInTheDocument()
  })

  it('navigates Gurukul Admin to /admin/dashboard after successful login', async () => {
    mockLogin.mockResolvedValueOnce({
      isGurukulAdmin: true,
      isCompanyAdmin: false,
    })
    mockUseAuth.mockReturnValue({
      login: mockLogin,
      loading: false,
      user: null,
    })

    const user = userEvent.setup()
    renderLogin()

    await user.type(screen.getByLabelText(/username/i), 'sateesh')
    await user.type(screen.getByLabelText(/password/i), 'admin123')
    await user.click(screen.getByRole('button', { name: /sign in/i }))

    expect(await screen.findByText('Admin Dashboard')).toBeInTheDocument()
  })
})
