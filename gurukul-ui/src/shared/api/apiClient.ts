const TOKEN_STORAGE_KEY = 'gurukul_access_token'
const REFRESH_TOKEN_STORAGE_KEY = 'gurukul_refresh_token'

export const AUTH_EXPIRED_EVENT = 'gurukul:auth-expired'
export const AUTH_REFRESHED_EVENT = 'gurukul:auth-refreshed'

export class ApiError extends Error {
  status: number
  code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY)
}

export function setStoredToken(token: string | null): void {
  if (token) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token)
  } else {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
  }
}

export function getStoredRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_TOKEN_STORAGE_KEY)
}

export function setStoredRefreshToken(token: string | null): void {
  if (token) {
    localStorage.setItem(REFRESH_TOKEN_STORAGE_KEY, token)
  } else {
    localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY)
  }
}

export function clearStoredAuth(): void {
  localStorage.removeItem(TOKEN_STORAGE_KEY)
  localStorage.removeItem(REFRESH_TOKEN_STORAGE_KEY)
}

type TokenRefresher = () => Promise<string | null>

let customTokenRefresher: TokenRefresher | null = null
let inflightRefresh: Promise<string | null> | null = null

export function registerTokenRefresher(refresher: TokenRefresher | null): void {
  customTokenRefresher = refresher
}

function dispatchAuthExpired(): void {
  clearStoredAuth()
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent(AUTH_EXPIRED_EVENT))
  }
}

function dispatchAuthRefreshed(token: string): void {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent(AUTH_REFRESHED_EVENT, { detail: { token } }))
  }
}

async function defaultRefreshWithKeycloak(): Promise<string | null> {
  const refreshToken = getStoredRefreshToken()
  if (!refreshToken) {
    return null
  }
  const params = new URLSearchParams({
    grant_type: 'refresh_token',
    client_id: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'gurukul-ui',
    refresh_token: refreshToken,
  })
  const clientSecret = import.meta.env.VITE_KEYCLOAK_CLIENT_SECRET
  if (clientSecret) {
    params.set('client_secret', clientSecret)
  }
  const realm = import.meta.env.VITE_KEYCLOAK_REALM || 'gurukul'
  const res = await fetch(`/realms/${realm}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: params,
  })
  if (!res.ok) {
    return null
  }
  const data = (await res.json()) as { access_token?: string; refresh_token?: string }
  if (!data.access_token) {
    return null
  }
  setStoredToken(data.access_token)
  if (data.refresh_token) {
    setStoredRefreshToken(data.refresh_token)
  }
  dispatchAuthRefreshed(data.access_token)
  return data.access_token
}

export async function refreshAccessToken(): Promise<string | null> {
  if (inflightRefresh) {
    return inflightRefresh
  }
  inflightRefresh = (async () => {
    try {
      const nextToken = customTokenRefresher
        ? await customTokenRefresher()
        : await defaultRefreshWithKeycloak()
      if (!nextToken) {
        dispatchAuthExpired()
        return null
      }
      return nextToken
    } catch {
      dispatchAuthExpired()
      return null
    } finally {
      inflightRefresh = null
    }
  })()
  return inflightRefresh
}

interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown
  skipAuth?: boolean
  _retried?: boolean
}

function buildPayloadAndHeaders(
  body: unknown,
  customHeaders: HeadersInit | undefined,
  skipAuth: boolean,
  overrideToken?: string,
): { headers: Headers; payload: BodyInit | undefined } {
  const headers = new Headers(customHeaders)
  if (!skipAuth) {
    const token = overrideToken ?? getStoredToken()
    if (token) {
      headers.set('Authorization', `Bearer ${token}`)
    }
  }

  let payload: BodyInit | undefined
  if (body instanceof FormData) {
    payload = body
  } else if (body instanceof URLSearchParams) {
    payload = body
    if (!headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/x-www-form-urlencoded')
    }
  } else if (body !== undefined) {
    payload = JSON.stringify(body)
    if (!headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json')
    }
  }
  return { headers, payload }
}

/**
 * Common API client shared across all microservice modules (auth, course, subscription, quiz).
 * Automatically attaches Bearer JWT, handles deduplicated 401 refresh + retry, and normalizes errors.
 */
export async function apiRequest<T>(url: string, options: RequestOptions = {}): Promise<T> {
  const { body, skipAuth = false, _retried = false, headers: customHeaders, ...rest } = options
  const { headers, payload } = buildPayloadAndHeaders(body, customHeaders, skipAuth)

  let response = await fetch(url, {
    ...rest,
    headers,
    body: payload,
  })

  if (response.status === 401 && !skipAuth && !_retried) {
    const refreshedToken = await refreshAccessToken()
    if (refreshedToken) {
      const retry = buildPayloadAndHeaders(body, customHeaders, false, refreshedToken)
      response = await fetch(url, {
        ...rest,
        headers: retry.headers,
        body: retry.payload,
      })
    }
  }

  if (!response.ok) {
    let errorMessage = response.statusText || 'Request failed'
    let errorCode = `HTTP_${response.status}`
    try {
      const errJson = (await response.json()) as {
        message?: string
        error?: string
        error_description?: string
      }
      errorMessage = errJson.message || errJson.error_description || errorMessage
      errorCode = errJson.error || errorCode
    } catch {
      // Non-JSON error response
    }
    throw new ApiError(response.status, errorCode, errorMessage)
  }

  if (response.status === 204) {
    return undefined as T
  }

  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    return (await response.json()) as T
  }
  return (await response.text()) as unknown as T
}

export const apiClient = {
  get: <T>(url: string, options?: RequestOptions) =>
    apiRequest<T>(url, { ...options, method: 'GET' }),
  post: <T>(url: string, body?: unknown, options?: RequestOptions) =>
    apiRequest<T>(url, { ...options, method: 'POST', body }),
  put: <T>(url: string, body?: unknown, options?: RequestOptions) =>
    apiRequest<T>(url, { ...options, method: 'PUT', body }),
  patch: <T>(url: string, body?: unknown, options?: RequestOptions) =>
    apiRequest<T>(url, { ...options, method: 'PATCH', body }),
  delete: <T>(url: string, options?: RequestOptions) =>
    apiRequest<T>(url, { ...options, method: 'DELETE' }),
}
