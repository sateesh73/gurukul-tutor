import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { useAuth } from './AuthContext'

interface ProtectedRouteProps {
  children: ReactNode
  requireGurukulAdmin?: boolean
  requireCompanyAdmin?: boolean
  maxAccessLevel?: number
}

export function ProtectedRoute({
  children,
  requireGurukulAdmin = false,
  requireCompanyAdmin = false,
  maxAccessLevel,
}: ProtectedRouteProps) {
  const { user, logout } = useAuth()
  const location = useLocation()

  if (!user) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />
  }

  const denied =
    (requireGurukulAdmin && !user.isGurukulAdmin) ||
    (requireCompanyAdmin && !user.isCompanyAdmin && !user.isGurukulAdmin && !user.isContextSwitched) ||
    (maxAccessLevel !== undefined && user.accessLevel > maxAccessLevel)

  if (denied) {
    return (
      <div className="min-h-[60vh] flex items-center justify-center p-6">
        <Card className="max-w-md w-full space-y-4 text-center">
          <Badge tone="error">403 · Access Denied</Badge>
          <h1 className="font-display text-2xl font-bold text-ink">Insufficient Permissions</h1>
          <p className="text-sm text-ink-muted">
            Your account (<span className="font-mono">{user.username}</span>, Access Level{' '}
            <span className="font-mono">{user.accessLevel}</span>) does not have permission to view this dashboard.
          </p>
          <div className="flex justify-center gap-3 pt-2">
            <Button variant="outline" onClick={() => window.history.back()}>
              Go Back
            </Button>
            <Button variant="danger" onClick={logout}>
              Sign Out
            </Button>
          </div>
        </Card>
      </div>
    )
  }

  return <>{children}</>
}
