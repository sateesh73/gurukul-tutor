import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { ThemeToggle } from '../../shared/components/ThemeToggle'
import { authApi } from './authApi'

export function SignUpPage() {
  const [institutionName, setInstitutionName] = useState('')
  const [contactEmail, setContactEmail] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleRequestAccess = async (e: FormEvent) => {
    e.preventDefault()
    if (!institutionName.trim() || !contactEmail.trim()) return
    setSubmitting(true)
    setError(null)
    try {
      await authApi.submitOnboardingRequest(institutionName.trim(), contactEmail.trim())
      setSubmitted(true)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to submit onboarding request')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col">
      <header className="px-6 py-4 flex items-center justify-between max-w-6xl w-full mx-auto">
        <Link to="/login" className="flex items-center gap-3">
          <div className="h-9 w-9 rounded-xl bg-brand-container text-white flex items-center justify-center font-display font-bold text-lg">
            G
          </div>
          <span className="font-display text-lg font-bold text-ink">Gurukul Tutor</span>
        </Link>
        <ThemeToggle />
      </header>

      <div className="flex-1 flex items-center justify-center px-6 py-10">
        <Card className="max-w-lg w-full p-8 space-y-6">
          <div className="space-y-2">
            <Badge tone="tertiary">Institution Onboarding</Badge>
            <h1 className="font-display text-2xl font-bold text-ink">Request Access</h1>
            <p className="text-sm text-ink-muted leading-relaxed">
              Accounts on Gurukul Tutor are provisioned directly by your school, college, or
              coaching institute administrator to keep every organization&apos;s workspace isolated
              and secure.
            </p>
          </div>

          <div className="rounded-xl border border-outline-variant/60 bg-surface-low p-4 space-y-2 text-xs text-ink-muted">
            <p className="font-semibold text-ink">How to get started:</p>
            <ul className="list-disc pl-4 space-y-1">
              <li>
                <strong>Students &amp; Faculty:</strong> Ask your institution&apos;s Company Admin
                to invite your account from the Institution Dashboard.
              </li>
              <li>
                <strong>New Partner Institutions:</strong> Submit your details below to connect with
                our platform onboarding team.
              </li>
            </ul>
          </div>

          {submitted ? (
            <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-ink space-y-1">
              <p className="font-semibold">Onboarding Request Recorded</p>
              <p>
                Thank you! Our team will reach out to <strong>{contactEmail}</strong> regarding{' '}
                <strong>{institutionName}</strong>.
              </p>
            </div>
          ) : (
            <form onSubmit={handleRequestAccess} className="space-y-4">
              {error && (
                <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
                  {error}
                </div>
              )}
              <Input
                label="Institution / Organization Name"
                placeholder="e.g. Horizon Academy"
                value={institutionName}
                onChange={(e) => setInstitutionName(e.target.value)}
                required
              />
              <Input
                label="Administrator Email"
                type="email"
                placeholder="admin@horizonacademy.edu"
                value={contactEmail}
                onChange={(e) => setContactEmail(e.target.value)}
                required
              />
              <Button type="submit" className="w-full py-2.5" disabled={submitting}>
                {submitting ? 'Submitting...' : 'Request Institution Onboarding'}
              </Button>
            </form>
          )}

          <p className="text-center text-xs text-ink-muted">
            Already have credentials?{' '}
            <Link to="/login" className="font-semibold text-brand hover:underline">
              Back to Sign In
            </Link>
          </p>
        </Card>
      </div>
    </div>
  )
}
