import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  AUTH_EXPIRED_EVENT,
  AUTH_REFRESHED_EVENT,
  clearStoredAuth,
  getStoredRefreshToken,
  getStoredToken,
  registerTokenRefresher,
  setStoredRefreshToken,
  setStoredToken,
} from '../../shared/api/apiClient'
import { authApi } from './authApi'
import { ACCESS_LEVEL_MAP, type AccessRole, type AuthUser } from './types'

interface AuthContextValue {
  user: AuthUser | null
  token: string | null
  loading: boolean
  login: (username: string, password: string) => Promise<AuthUser>
  logout: () => void
  hasMinAccess: (requiredLevel: number) => boolean
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

interface JwtPayload {
  sub?: string
  preferred_username?: string
  email?: string
  company_id?: number | string
  companyId?: number | string
  exp?: number
  realm_access?: { roles?: string[] }
  resource_access?: Record<string, { roles?: string[] }>
}

function decodeJwtPayload(token: string): JwtPayload | null {
  try {
    const [, payload] = token.split('.')
    if (!payload) return null
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(base64)) as JwtPayload
  } catch {
    return null
  }
}

function resolveAccessRole(roles: string[]): AccessRole {
  const normalized = roles.map((r) => r.replace(/^ROLE_/i, '').toUpperCase())
  if (normalized.includes('GURUKUL_ADMIN') || normalized.includes('ADMIN')) return 'ADMIN'
  if (normalized.includes('ASSOCIATE')) return 'ASSOCIATE'
  if (normalized.includes('TEACHER')) return 'TEACHER'
  if (normalized.includes('STUDENT')) return 'STUDENT'
  return 'TEMP'
}

function buildAuthUser(token: string): AuthUser | null {
  const claims = decodeJwtPayload(token)
  if (!claims) return null
  if (claims.exp && claims.exp * 1000 < Date.now()) {
    return null
  }

  const realmRoles = claims.realm_access?.roles || []
  const clientRoles = Object.values(claims.resource_access || {}).flatMap((c) => c.roles || [])
  const roles = Array.from(new Set([...realmRoles, ...clientRoles]))

  const rawCompany = claims.company_id ?? claims.companyId
  const companyId =
    typeof rawCompany === 'number'
      ? rawCompany
      : typeof rawCompany === 'string' && rawCompany.trim() !== ''
        ? Number(rawCompany)
        : null

  const access = resolveAccessRole(roles)
  const accessLevel = ACCESS_LEVEL_MAP[access]
  const hasGurukulRole = roles.some((r) => r.replace(/^ROLE_/i, '').toUpperCase() === 'GURUKUL_ADMIN')
  const isGurukulAdmin = hasGurukulRole || (access === 'ADMIN' && companyId === 1)
  const isCompanyAdmin = !isGurukulAdmin && access === 'ADMIN'

  return {
    sub: claims.sub || '',
    username: claims.preferred_username || claims.sub || 'user',
    email: claims.email || '',
    companyId: Number.isFinite(companyId) ? companyId : null,
    roles,
    access,
    accessLevel,
    isGurukulAdmin,
    isCompanyAdmin,
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => getStoredToken())
  const [user, setUser] = useState<AuthUser | null>(() => {
    const stored = getStoredToken()
    return stored ? buildAuthUser(stored) : null
  })
  const [loading, setLoading] = useState(false)

  const logout = useCallback(() => {
    clearStoredAuth()
    setToken(null)
    setUser(null)
  }, [])

  const refreshSession = useCallback(async (): Promise<string | null> => {
    const rt = getStoredRefreshToken()
    if (!rt) {
      return null
    }
    try {
      const resp = await authApi.refreshWithKeycloak(rt)
      if (!resp.access_token) {
        return null
      }
      setStoredToken(resp.access_token)
      if (resp.refresh_token) {
        setStoredRefreshToken(resp.refresh_token)
      }
      setToken(resp.access_token)
      return resp.access_token
    } catch {
      return null
    }
  }, [])

  useEffect(() => {
    registerTokenRefresher(refreshSession)
    const onExpired = () => {
      clearStoredAuth()
      setToken(null)
      setUser(null)
    }
    const onRefreshed = (e: Event) => {
      const nextToken = (e as CustomEvent<{ token?: string }>).detail?.token
      if (nextToken) {
        setToken(nextToken)
      }
    }
    window.addEventListener(AUTH_EXPIRED_EVENT, onExpired)
    window.addEventListener(AUTH_REFRESHED_EVENT, onRefreshed)
    return () => {
      registerTokenRefresher(null)
      window.removeEventListener(AUTH_EXPIRED_EVENT, onExpired)
      window.removeEventListener(AUTH_REFRESHED_EVENT, onRefreshed)
    }
  }, [refreshSession])

  // Proactive session refresh before JWT expires
  useEffect(() => {
    if (!token) return
    const claims = decodeJwtPayload(token)
    if (!claims?.exp) return
    const rt = getStoredRefreshToken()
    if (!rt) return

    const msUntilRefresh = Math.max(0, claims.exp * 1000 - Date.now() - 60_000)
    const timerId = window.setTimeout(() => {
      void refreshSession().then((next) => {
        if (!next) {
          logout()
        }
      })
    }, msUntilRefresh)
    return () => window.clearTimeout(timerId)
  }, [token, refreshSession, logout])

  useEffect(() => {
    if (!token) {
      setUser(null)
      return
    }
    const parsed = buildAuthUser(token)
    if (!parsed) {
      clearStoredAuth()
      setToken(null)
      setUser(null)
      return
    }
    setUser(parsed)
    authApi
      .getMe()
      .then((me) => {
        setUser((prev) =>
          prev
            ? {
                ...prev,
                userId: me.userId,
                companyId: me.companyId ?? prev.companyId,
                access: me.access ?? prev.access,
                accessLevel: ACCESS_LEVEL_MAP[me.access ?? prev.access],
                email: me.email || prev.email,
              }
            : prev,
        )
      })
      .catch(() => {
        // Keep JWT-derived user if auth-service /me is unreachable
      })
  }, [token])

  const login = useCallback(async (username: string, password: string) => {
    setLoading(true)
    try {
      const resp = await authApi.loginWithKeycloak(username, password)
      setStoredToken(resp.access_token)
      if (resp.refresh_token) {
        setStoredRefreshToken(resp.refresh_token)
      }
      setToken(resp.access_token)
      const parsed = buildAuthUser(resp.access_token)
      if (!parsed) {
        throw new Error('Invalid session token received')
      }
      setUser(parsed)
      return parsed
    } finally {
      setLoading(false)
    }
  }, [])

  const hasMinAccess = useCallback(
    (requiredLevel: number) => {
      if (!user) return false
      return user.accessLevel <= requiredLevel
    },
    [user],
  )

  return (
    <AuthContext.Provider value={{ user, token, loading, login, logout, hasMinAccess }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
