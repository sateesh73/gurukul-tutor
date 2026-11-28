import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ProtectedRoute } from './ProtectedRoute'

const mockUseAuth = vi.fn()

vi.mock('./AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

describe('ProtectedRoute', () => {
  it('redirects unauthenticated users to /login', () => {
    mockUseAuth.mockReturnValue({
      user: null,
      logout: vi.fn(),
    })

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <Routes>
          <Route path="/login" element={<div>Login Screen</div>} />
          <Route
            path="/admin/dashboard"
            element={
              <ProtectedRoute requireGurukulAdmin>
                <div>Secret Admin</div>
              </ProtectedRoute>
            }
          />
        </Routes>
      </MemoryRouter>,
    )

    expect(screen.getByText('Login Screen')).toBeInTheDocument()
    expect(screen.queryByText('Secret Admin')).not.toBeInTheDocument()
  })

  it('renders 403 Insufficient Permissions for non-GurukulAdmin on Gurukul Admin route', () => {
    mockUseAuth.mockReturnValue({
      user: {
        username: 'oxford_admin',
        accessLevel: 1,
        isGurukulAdmin: false,
        isCompanyAdmin: true,
      },
      logout: vi.fn(),
    })

    render(
      <MemoryRouter initialEntries={['/admin/dashboard']}>
        <Routes>
          <Route
            path="/admin/dashboard"
            element={
              <ProtectedRoute requireGurukulAdmin>
                <div>Secret Admin</div>
              </ProtectedRoute>
            }
          />
        </Routes>
      </MemoryRouter>,
    )

    expect(screen.getByText('403 · Access Denied')).toBeInTheDocument()
    expect(screen.getByText('Insufficient Permissions')).toBeInTheDocument()
    expect(screen.queryByText('Secret Admin')).not.toBeInTheDocument()
  })
})
