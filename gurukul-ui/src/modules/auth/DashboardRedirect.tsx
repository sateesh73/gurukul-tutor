import { Navigate } from 'react-router'
import { useAuth } from './AuthContext'

export function DashboardRedirect() {
  const { user } = useAuth()

  if (!user) {
    return <Navigate to="/login" replace />
  }
  if (user.isGurukulAdmin) {
    return <Navigate to="/admin/dashboard" replace />
  }
  if (user.isCompanyAdmin) {
    return <Navigate to="/company/dashboard" replace />
  }
  return <Navigate to="/courses" replace />
}
