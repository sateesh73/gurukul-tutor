import { describe, expect, it, vi } from 'vitest'
import { ApiError, apiClient, getStoredToken, setStoredToken } from './apiClient'

describe('apiClient', () => {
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
})
