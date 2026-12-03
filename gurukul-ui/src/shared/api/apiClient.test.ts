import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  AUTH_EXPIRED_EVENT,
  AUTH_REFRESHED_EVENT,
  ApiError,
  apiClient,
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
} from './apiClient'

describe('apiClient', () => {
  beforeEach(() => {
    clearStoredAuth()
    registerTokenRefresher(null)
    vi.restoreAllMocks()
  })
  it('stores and retrieves JWT token from localStorage', () => {
    expect(getStoredToken()).toBeNull()
    setStoredToken('abc.def.ghi')
    expect(getStoredToken()).toBe('abc.def.ghi')
    setStoredToken(null)
    expect(getStoredToken()).toBeNull()
  })

  it('attaches Bearer token and serializes JSON body by default', async () => {
    setStoredToken('jwt-123')
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const result = await apiClient.post<{ ok: boolean }>('/api/v1/test', { name: 'Gurukul' })
    expect(result).toEqual({ ok: true })
    expect(fetchMock).toHaveBeenCalledTimes(1)

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/v1/test')
    const headers = init?.headers as Headers
    expect(headers.get('Authorization')).toBe('Bearer jwt-123')
    expect(headers.get('Content-Type')).toBe('application/json')
    expect(init?.body).toBe(JSON.stringify({ name: 'Gurukul' }))
  })

  it('skips Authorization header when skipAuth is true and supports URLSearchParams', async () => {
    setStoredToken('jwt-123')
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ access_token: 'new-token' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const params = new URLSearchParams({ grant_type: 'password' })
    await apiClient.post('/realms/gurukul/protocol/openid-connect/token', params, {
      skipAuth: true,
    })

    const [, init] = fetchMock.mock.calls[0]
    const headers = init?.headers as Headers
    expect(headers.get('Authorization')).toBeNull()
    expect(headers.get('Content-Type')).toBe('application/x-www-form-urlencoded')
  })

  it('preserves FormData without forcing Content-Type header', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ lessonId: 'l1' }), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
      }),
    )

    const fd = new FormData()
    fd.append('title', 'Intro Video')
    await apiClient.post('/api/v1/courses/c1/modules/m1/lessons/upload', fd)

    const [, init] = fetchMock.mock.calls[0]
    const headers = init?.headers as Headers
    expect(headers.get('Content-Type')).toBeNull()
    expect(init?.body).toBe(fd)
  })

  it('handles 204 No Content and throws ApiError on error responses', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(new Response(null, { status: 204 }))
    await expect(apiClient.delete('/api/v1/companies/2')).resolves.toBeUndefined()

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({ error: 'FORBIDDEN', message: 'Insufficient privileges' }),
        { status: 403, headers: { 'Content-Type': 'application/json' } },
      ),
    )
    await expect(apiClient.get('/api/v1/users')).rejects.toMatchObject({
      name: 'ApiError',
      status: 403,
      code: 'FORBIDDEN',
      message: 'Insufficient privileges',
    })

    const err = new ApiError(401, 'UNAUTHORIZED', 'Invalid token')
    expect(err.status).toBe(401)
  })

  it('retries once after 401 when token refresh succeeds and emits auth-refreshed', async () => {
    setStoredToken('expired-tok')
    setStoredRefreshToken('refresh-123')
    const refreshedEvents: string[] = []
    const onRefreshed = (e: Event) => {
      refreshedEvents.push((e as CustomEvent<{ token: string }>).detail.token)
    }
    window.addEventListener(AUTH_REFRESHED_EVENT, onRefreshed)

    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.includes('/protocol/openid-connect/token')) {
        return new Response(
          JSON.stringify({ access_token: 'fresh-tok', refresh_token: 'refresh-456' }),
          { status: 200, headers: { 'Content-Type': 'application/json' } },
        )
      }
      const auth = new Headers(init?.headers).get('Authorization')
      if (auth === 'Bearer fresh-tok') {
        return new Response(JSON.stringify({ data: 'ok' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      return new Response(JSON.stringify({ message: 'Expired' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      })
    })

    const res = await apiClient.get<{ data: string }>('/api/v1/protected')
    expect(res).toEqual({ data: 'ok' })
    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(getStoredToken()).toBe('fresh-tok')
    expect(getStoredRefreshToken()).toBe('refresh-456')
    expect(refreshedEvents).toEqual(['fresh-tok'])
    window.removeEventListener(AUTH_REFRESHED_EVENT, onRefreshed)
  })

  it('deduplicates concurrent 401 refreshes across parallel requests', async () => {
    setStoredToken('expired-tok')
    setStoredRefreshToken('refresh-123')
    let refreshCalls = 0

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.includes('/protocol/openid-connect/token')) {
        refreshCalls += 1
        return new Response(JSON.stringify({ access_token: 'fresh-tok' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      const auth = new Headers(init?.headers).get('Authorization')
      if (auth === 'Bearer fresh-tok') {
        return new Response(JSON.stringify({ path: url }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      return new Response(JSON.stringify({ message: 'Unauthorized' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      })
    })

    const [r1, r2] = await Promise.all([
      apiClient.get<{ path: string }>('/api/v1/one'),
      apiClient.get<{ path: string }>('/api/v1/two'),
    ])
    expect(r1.path).toBe('/api/v1/one')
    expect(r2.path).toBe('/api/v1/two')
    expect(refreshCalls).toBe(1)
  })

  it('clears stored auth and dispatches gurukul:auth-expired when refresh fails on 401', async () => {
    setStoredToken('expired-tok')
    setStoredRefreshToken('bad-refresh')
    let expiredFired = false
    const onExpired = () => {
      expiredFired = true
    }
    window.addEventListener(AUTH_EXPIRED_EVENT, onExpired)

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input)
      if (url.includes('/protocol/openid-connect/token')) {
        return new Response(JSON.stringify({ error: 'invalid_grant' }), {
          status: 400,
          headers: { 'Content-Type': 'application/json' },
        })
      }
      return new Response(JSON.stringify({ message: 'Unauthorized' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      })
    })

    await expect(apiClient.get('/api/v1/protected')).rejects.toMatchObject({ status: 401 })
    expect(expiredFired).toBe(true)
    expect(getStoredToken()).toBeNull()
    expect(getStoredRefreshToken()).toBeNull()
    window.removeEventListener(AUTH_EXPIRED_EVENT, onExpired)
  })

  it('attaches X-Company-Context and X-Access-Context headers unless skipCompanyContext is true', async () => {
    setStoredToken('jwt-123')
    setActiveCompanyId(2)
    setActiveAccess('TEACHER')
    expect(getActiveCompanyId()).toBe(2)
    expect(getActiveAccess()).toBe('TEACHER')

    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      )

    await apiClient.get('/api/v1/users')
    const headers1 = fetchMock.mock.calls[0][1]?.headers as Headers
    expect(headers1.get('X-Company-Context')).toBe('2')
    expect(headers1.get('X-Access-Context')).toBe('TEACHER')

    await apiClient.get('/api/v1/companies', { skipCompanyContext: true })
    const headers2 = fetchMock.mock.calls[1][1]?.headers as Headers
    expect(headers2.get('X-Company-Context')).toBeNull()
    expect(headers2.get('X-Access-Context')).toBeNull()
  })
})
