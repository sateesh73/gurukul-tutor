import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError } from '../../shared/api/apiClient'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { ThemeToggle } from '../../shared/components/ThemeToggle'
import { useAuth } from './AuthContext'

export function LoginPage() {
  const { login, loading } = useAuth()
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    try {
      const signedIn = await login(username.trim(), password)
      if (signedIn.isGurukulAdmin) {
        navigate('/admin/dashboard', { replace: true })
      } else if (signedIn.isCompanyAdmin) {
        navigate('/company/dashboard', { replace: true })
      } else {
        navigate('/courses', { replace: true })
      }
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
      } else {
        setError('Unable to sign in. Please check your username and password.')
      }
    }
  }

  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col">
      <header className="px-6 py-4 flex items-center justify-between max-w-6xl w-full mx-auto">
        <div className="flex items-center gap-3">
          <div className="h-9 w-9 rounded-xl bg-brand-container text-white flex items-center justify-center font-display font-bold text-lg">
            G
          </div>
          <span className="font-display text-lg font-bold text-ink">Gurukul Tutor</span>
        </div>
        <ThemeToggle />
      </header>

      <div className="flex-1 flex items-center justify-center px-6 py-10">
        <div className="max-w-5xl w-full grid gap-8 lg:grid-cols-2 items-center">
          {/* Editorial left panel */}
          <div className="space-y-6">
            <span className="inline-flex items-center rounded-full bg-secondary-container px-3 py-1 text-xs font-semibold text-on-secondary-container">
              Learning Platform
            </span>
            <h1 className="font-display text-4xl font-bold tracking-tight text-ink leading-tight">
              One platform for schools, colleges &amp; coaching institutes.
            </h1>
            <p className="text-base text-ink-muted leading-relaxed">
              Manage courses, faculty, students, and subscriptions from a unified workspace tailored to your role.
            </p>
            <div className="grid grid-cols-2 gap-3 pt-2">
              <Card tone="low" className="p-4">
                <p className="text-xs font-semibold text-ink-muted">Gurukul Admin</p>
                <p className="mt-1 text-xs font-semibold text-brand">Platform &amp; Products</p>
              </Card>
              <Card tone="low" className="p-4">
                <p className="text-xs font-semibold text-ink-muted">Company Admin</p>
                <p className="mt-1 text-xs font-semibold text-brand">Institute &amp; Faculty</p>
              </Card>
            </div>
          </div>

          {/* Sign in card */}
          <Card className="p-8 space-y-6">
            <div>
              <h2 className="font-display text-2xl font-bold text-ink">Sign In</h2>
              <p className="mt-1 text-sm text-ink-muted">
                Enter your credentials to access your dashboard.
              </p>
            </div>

            {error && (
              <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <Input
                label="Username"
                placeholder="Enter your username"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                autoComplete="username"
              />
              <Input
                label="Password"
                type="password"
                placeholder="Enter your password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                autoComplete="current-password"
              />
              <div className="flex justify-end">
                <Link to="/reset-password" className="text-xs font-semibold text-brand hover:underline">
                  Forgot password?
                </Link>
              </div>
              <Button type="submit" className="w-full py-2.5" disabled={loading}>
                {loading ? 'Signing in...' : 'Sign In'}
              </Button>
            </form>

            <p className="text-center text-xs text-ink-muted">
              New institution or need access?{' '}
              <Link to="/signup" className="font-semibold text-brand hover:underline">
                Request Access
              </Link>
            </p>
          </Card>
        </div>
      </div>
    </div>
  )
}
