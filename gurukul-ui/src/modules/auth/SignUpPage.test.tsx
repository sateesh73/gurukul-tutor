import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ThemeProvider } from '../../shared/theme/ThemeProvider'
import { authApi } from './authApi'
import { SignUpPage } from './SignUpPage'

describe('SignUpPage', () => {
  it('renders Institution Onboarding request view without auth infrastructure jargon and records onboarding requests', async () => {
    const submitSpy = vi.spyOn(authApi, 'submitOnboardingRequest').mockResolvedValue({
      id: 1,
      institutionName: 'Horizon Academy',
      contactEmail: 'admin@horizonacademy.edu',
      status: 'PENDING',
      provisionedCompanyId: null,
      provisionedCompanyCode: null,
      reviewedBy: null,
      reviewedAt: null,
      createdAt: '2026-12-13T10:00:00Z',
    })
    const user = userEvent.setup()

    render(
      <ThemeProvider>
        <MemoryRouter>
          <SignUpPage />
        </MemoryRouter>
      </ThemeProvider>,
    )

    expect(screen.getByText('Institution Onboarding')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Request Access' })).toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/keycloak|realm|oidc/i)

    await user.type(screen.getByLabelText(/institution \/ organization name/i), 'Horizon Academy')
    await user.type(screen.getByLabelText(/administrator email/i), 'admin@horizonacademy.edu')
    await user.click(screen.getByRole('button', { name: /request institution onboarding/i }))

    expect(await screen.findByText('Onboarding Request Recorded')).toBeInTheDocument()
    expect(screen.getByText(/Horizon Academy/)).toBeInTheDocument()
    expect(screen.getByText(/admin@horizonacademy.edu/)).toBeInTheDocument()
    expect(submitSpy).toHaveBeenCalledWith('Horizon Academy', 'admin@horizonacademy.edu')
  })
})
