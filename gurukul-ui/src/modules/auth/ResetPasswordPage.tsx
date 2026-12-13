import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { ThemeToggle } from '../../shared/components/ThemeToggle'
import { authApi } from './authApi'

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const initialToken = searchParams.get('token') ?? ''

  const [emailOrUsername, setEmailOrUsername] = useState('')
  const [token, setToken] = useState(initialToken)
  const [newPassword, setNewPassword] = useState('')
  const [mode, setMode] = useState<'request' | 'confirm'>(initialToken ? 'confirm' : 'request')
  const [submitting, setSubmitting] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  const handleRequestReset = async (e: FormEvent) => {
    e.preventDefault()
    if (!emailOrUsername.trim()) return
    setSubmitting(true)
    setError(null)
    setMessage(null)
    try {
      const res = await authApi.forgotPassword(emailOrUsername.trim())
      setMessage(res.message)
      setMode('confirm')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to request password reset')
    } finally {
      setSubmitting(false)
    }
  }

  const handleConfirmReset = async (e: FormEvent) => {
    e.preventDefault()
    if (!token.trim() || newPassword.length < 6) return
    setSubmitting(true)
    setError(null)
    setMessage(null)
    try {
      const res = await authApi.resetPassword(token.trim(), newPassword)
      setMessage(res.message)
      setNewPassword('')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to reset password')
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
        <Card className="max-w-md w-full p-8 space-y-6">
          <div className="space-y-2">
            <Badge tone="tertiary">Account Recovery</Badge>
            <h1 className="font-display text-2xl font-bold text-ink">
              {mode === 'request' ? 'Forgot Password' : 'Reset Password'}
            </h1>
            <p className="text-sm text-ink-muted">
              {mode === 'request'
                ? 'Enter your username or email address to receive a password reset link.'
                : 'Enter the reset token from your email and choose a new password.'}
            </p>
          </div>

          {message && (
            <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-ink">
              {message}
            </div>
          )}

          {error && (
            <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
              {error}
            </div>
          )}

          {mode === 'request' ? (
            <form onSubmit={handleRequestReset} className="space-y-4">
              <Input
                label="Email or Username"
                placeholder="e.g. admin@horizonacademy.edu"
                value={emailOrUsername}
                onChange={(e) => setEmailOrUsername(e.target.value)}
                required
              />
              <Button type="submit" className="w-full py-2.5" disabled={submitting}>
                {submitting ? 'Sending...' : 'Send Reset Link'}
              </Button>
            </form>
          ) : (
            <form onSubmit={handleConfirmReset} className="space-y-4">
              <Input
                label="Reset Token"
                placeholder="Paste token from email"
                value={token}
                onChange={(e) => setToken(e.target.value)}
                required
              />
              <Input
                label="New Password"
                type="password"
                placeholder="Minimum 6 characters"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                minLength={6}
                required
              />
              <Button type="submit" className="w-full py-2.5" disabled={submitting}>
                {submitting ? 'Resetting...' : 'Update Password'}
              </Button>
            </form>
          )}

          <div className="flex items-center justify-between text-xs text-ink-muted">
            <button
              type="button"
              onClick={() => setMode((m) => (m === 'request' ? 'confirm' : 'request'))}
              className="font-semibold text-brand hover:underline cursor-pointer"
            >
              {mode === 'request' ? 'Already have a token?' : 'Resend reset link'}
            </button>
            <Link to="/login" className="font-semibold text-brand hover:underline">
              Back to Sign In
            </Link>
          </div>
        </Card>
      </div>
    </div>
  )
}
