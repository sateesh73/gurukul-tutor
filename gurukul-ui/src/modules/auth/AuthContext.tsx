import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  AUTH_EXPIRED_EVENT,
  AUTH_REFRESHED_EVENT,
  clearStoredAuth,
  getActiveAccess,
  getActiveCompanyId,
  getStoredRefreshToken,
  getStoredToken,
  registerTokenRefresher,
  setActiveAccess,
  setActiveCompanyId,
  setStoredRefreshToken,
  setStoredToken,
} from '../../shared/api/apiClient'
import { authApi } from './authApi'
import { ACCESS_LEVEL_MAP, type AccessRole, type AuthUser } from './types'

interface AuthContextValue {
  user: AuthUser | null
  token: string | null
  loading: boolean
  activeCompanyId: number | null
  login: (username: string, password: string) => Promise<AuthUser>
  logout: () => void
  hasMinAccess: (requiredLevel: number) => boolean
  switchCompany: (companyId: number | null) => Promise<void>
  switchAccess: (targetAccess: AccessRole | null) => Promise<void>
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

function isValidAccessRole(value: string | null): value is AccessRole {
  return value !== null && value in ACCESS_LEVEL_MAP
}

function resolveEffectiveContext(
  homeAccess: AccessRole,
  homeCompanyId: number | null,
  isHomeGurukulAdmin: boolean,
  canSwitchContext: boolean,
) {
  const storedCompanyId = canSwitchContext ? getActiveCompanyId() : null
  const storedAccessRaw = canSwitchContext ? getActiveAccess() : null
  const validStoredAccess =
    isValidAccessRole(storedAccessRaw) &&
    ACCESS_LEVEL_MAP[storedAccessRaw] >= ACCESS_LEVEL_MAP[homeAccess]
      ? storedAccessRaw
      : null

  const effectiveAccess = validStoredAccess ?? homeAccess
  const effectiveCompanyId = storedCompanyId ?? homeCompanyId
  const isCompanySwitched = Boolean(
    canSwitchContext && storedCompanyId !== null && storedCompanyId !== homeCompanyId,
  )
  const isAccessSwitched = Boolean(canSwitchContext && validStoredAccess !== null && validStoredAccess !== homeAccess)
  const isContextSwitched = isCompanySwitched || isAccessSwitched

  const isGurukulAdmin = isHomeGurukulAdmin && effectiveAccess === 'ADMIN' && !isCompanySwitched
  const isCompanyAdmin = effectiveAccess === 'ADMIN' && !isGurukulAdmin

  return {
    effectiveCompanyId,
    effectiveAccess,
    accessLevel: ACCESS_LEVEL_MAP[effectiveAccess],
    isGurukulAdmin,
    isCompanyAdmin,
    isContextSwitched,
  }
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

  const homeAccess = resolveAccessRole(roles)
  const hasGurukulRole = roles.some((r) => r.replace(/^ROLE_/i, '').toUpperCase() === 'GURUKUL_ADMIN')
  const homeCompanyId = Number.isFinite(companyId) ? companyId : null
  const isHomeGurukulAdmin = hasGurukulRole || (homeAccess === 'ADMIN' && homeCompanyId === 1)
  const isHomeGurukulAssociate = !isHomeGurukulAdmin && homeAccess === 'ASSOCIATE' && homeCompanyId === 1
  const canSwitchContext = isHomeGurukulAdmin || isHomeGurukulAssociate

  const ctx = resolveEffectiveContext(homeAccess, homeCompanyId, isHomeGurukulAdmin, canSwitchContext)

  return {
    sub: claims.sub || '',
    username: claims.preferred_username || claims.sub || 'user',
    email: claims.email || '',
    companyId: ctx.effectiveCompanyId,
    homeCompanyId,
    roles,
    access: ctx.effectiveAccess,
    accessLevel: ctx.accessLevel,
    homeAccess,
    isGurukulAdmin: ctx.isGurukulAdmin,
    isCompanyAdmin: ctx.isCompanyAdmin,
    canSwitchContext,
    isContextSwitched: ctx.isContextSwitched,
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => getStoredToken())
  const [activeCompanyId, setActiveCompanyState] = useState<number | null>(() => getActiveCompanyId())
  const [user, setUser] = useState<AuthUser | null>(() => {
    const stored = getStoredToken()
    return stored ? buildAuthUser(stored) : null
  })
  const [loading, setLoading] = useState(false)

  const logout = useCallback(() => {
    clearStoredAuth()
    setActiveCompanyState(null)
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
        setUser((prev) => {
          if (!prev) return prev
          const homeId = me.companyId ?? prev.homeCompanyId ?? prev.companyId
          const homeAccess = me.access ?? prev.homeAccess ?? prev.access
          const hasGurukulRole = prev.roles.some(
            (r) => r.replace(/^ROLE_/i, '').toUpperCase() === 'GURUKUL_ADMIN',
          )
          const isHomeGurukulAdmin = hasGurukulRole || (homeAccess === 'ADMIN' && homeId === 1)
          const isHomeGurukulAssociate =
            !isHomeGurukulAdmin && homeAccess === 'ASSOCIATE' && homeId === 1
          const canSwitchContext = isHomeGurukulAdmin || isHomeGurukulAssociate
          const ctx = resolveEffectiveContext(
            homeAccess,
            homeId,
            isHomeGurukulAdmin,
            canSwitchContext,
          )
          return {
            ...prev,
            userId: me.userId,
            homeCompanyId: homeId,
            homeAccess,
            companyId: ctx.effectiveCompanyId,
            access: ctx.effectiveAccess,
            accessLevel: ctx.accessLevel,
            email: me.email || prev.email,
            isGurukulAdmin: ctx.isGurukulAdmin,
            isCompanyAdmin: ctx.isCompanyAdmin,
            canSwitchContext,
            isContextSwitched: ctx.isContextSwitched,
          }
        })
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

  const applyContextSwitch = useCallback(
    async (companyId: number | null, targetAccess: AccessRole | null) => {
      const homeId = user?.homeCompanyId ?? 1
      const homeAccess = user?.homeAccess ?? user?.access ?? 'ADMIN'
      const effectiveCompanyId = companyId ?? homeId
      const effectiveAccess = targetAccess ?? homeAccess

      if (effectiveCompanyId === homeId && effectiveAccess === homeAccess) {
        await authApi.resetCompanyContext().catch(() => null)
        setActiveCompanyId(null)
        setActiveCompanyState(null)
        setActiveAccess(null)
      } else {
        const res = await authApi.switchCompanyContext(effectiveCompanyId, effectiveAccess)
        const nextCompanyId = res.activeCompanyId !== homeId ? res.activeCompanyId : null
        const nextAccess = res.effectiveAccess !== homeAccess ? res.effectiveAccess : null
        setActiveCompanyId(nextCompanyId)
        setActiveCompanyState(nextCompanyId)
        setActiveAccess(nextAccess)
      }

      setUser((prev) => {
        if (!prev) return prev
        const hId = prev.homeCompanyId ?? prev.companyId ?? 1
        const hAccess = prev.homeAccess ?? prev.access
        const hasGurukulRole = prev.roles.some(
          (r) => r.replace(/^ROLE_/i, '').toUpperCase() === 'GURUKUL_ADMIN',
        )
        const isHomeGurukulAdmin = hasGurukulRole || (hAccess === 'ADMIN' && hId === 1)
        const ctx = resolveEffectiveContext(hAccess, hId, isHomeGurukulAdmin, Boolean(prev.canSwitchContext))
        return {
          ...prev,
          companyId: ctx.effectiveCompanyId,
          access: ctx.effectiveAccess,
          accessLevel: ctx.accessLevel,
          isGurukulAdmin: ctx.isGurukulAdmin,
          isCompanyAdmin: ctx.isCompanyAdmin,
          isContextSwitched: ctx.isContextSwitched,
        }
      })
    },
    [user?.homeCompanyId, user?.homeAccess, user?.access],
  )

  const switchCompany = useCallback(
    async (companyId: number | null) => {
      const currentAccess = getActiveAccess()
      const validAccess = isValidAccessRole(currentAccess) ? currentAccess : null
      await applyContextSwitch(companyId, validAccess)
    },
    [applyContextSwitch],
  )

  const switchAccess = useCallback(
    async (targetAccess: AccessRole | null) => {
      await applyContextSwitch(getActiveCompanyId(), targetAccess)
    },
    [applyContextSwitch],
  )

  return (
    <AuthContext.Provider
      value={{ user, token, loading, activeCompanyId, login, logout, hasMinAccess, switchCompany, switchAccess }}
    >
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
