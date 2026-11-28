import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { ThemeToggle } from '../../shared/components/ThemeToggle'
import { authApi } from './authApi'
import type { AccessRole } from './types'

export function SignUpPage() {
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [companyId, setCompanyId] = useState('1')
  const [access, setAccess] = useState<AccessRole>('STUDENT')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSuccess(null)
    setSubmitting(true)
    try {
      await authApi.createUser({
        username: username.trim(),
        email: email.trim(),
        password,
        companyId: Number(companyId),
        access,
      })
      setSuccess('Account created! Redirecting to Sign In...')
      setTimeout(() => navigate('/login'), 1200)
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('Unable to create account right now. Please try again.')
      }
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
          <div className="space-y-1.5">
            <h1 className="font-display text-2xl font-bold text-ink">Create Account</h1>
            <p className="text-sm text-ink-muted">
              Register an account under your school or institute.
            </p>
          </div>

          {error && (
            <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
              {error}
            </div>
          )}
          {success && (
            <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-on-success-container">
              {success}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <Input
              label="Username"
              placeholder="e.g. priya.nair"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
            />
            <Input
              label="Email"
              type="email"
              placeholder="priya@institute.edu"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
            <Input
              label="Password"
              type="password"
              placeholder="Minimum 6 characters"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            <div className="grid grid-cols-2 gap-3">
              <Input
                label="Institution ID"
                type="number"
                min={1}
                value={companyId}
                onChange={(e) => setCompanyId(e.target.value)}
                required
              />
              <Select
                label="Role"
                value={access}
                onChange={(e) => setAccess(e.target.value as AccessRole)}
              >
                <option value="STUDENT">Student</option>
                <option value="TEACHER">Teacher</option>
                <option value="ASSOCIATE">Associate</option>
                <option value="TEMP">Guest</option>
              </Select>
            </div>
            <Button type="submit" className="w-full py-2.5" disabled={submitting}>
              {submitting ? 'Creating Account...' : 'Create Account'}
            </Button>
          </form>

          <p className="text-center text-xs text-ink-muted">
            Already registered?{' '}
            <Link to="/login" className="font-semibold text-brand hover:underline">
              Sign In
            </Link>
          </p>
        </Card>
      </div>
    </div>
  )
}
