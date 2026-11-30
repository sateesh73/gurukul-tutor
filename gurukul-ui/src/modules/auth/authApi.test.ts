import { describe, expect, it, vi } from 'vitest'
import { apiClient } from '../../shared/api/apiClient'
import { authApi } from './authApi'

describe('authApi', () => {
  it('calls token endpoint without auth header for loginWithKeycloak', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      access_token: 'tok',
      expires_in: 300,
      token_type: 'Bearer',
    })

    const res = await authApi.loginWithKeycloak('sateesh', 'admin123')
    expect(res.access_token).toBe('tok')
    expect(postSpy).toHaveBeenCalledTimes(1)
    const [url, body, opts] = postSpy.mock.calls[0]
    expect(url).toBe('/realms/gurukul/protocol/openid-connect/token')
    expect(body).toBeInstanceOf(URLSearchParams)
    expect((body as URLSearchParams).get('username')).toBe('sateesh')
    expect((body as URLSearchParams).get('client_id')).toBe('gurukul-ui')
    expect(opts).toEqual({ skipAuth: true })
  })

  it('calls /api/v1/auth/me, companies CRUD, and users CRUD endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({})
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({})
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue(undefined)

    await authApi.getMe()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/auth/me')

    await authApi.getCompanies()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/companies')

    await authApi.createCompany({ name: 'MIT', code: 'MIT' })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/companies', { name: 'MIT', code: 'MIT' })

    await authApi.updateCompany(2, { name: 'MIT Updated', code: 'MIT' })
    expect(putSpy).toHaveBeenCalledWith('/api/v1/companies/2', { name: 'MIT Updated', code: 'MIT' })

    await authApi.deleteCompany(2)
    expect(delSpy).toHaveBeenCalledWith('/api/v1/companies/2')

    await authApi.getUsers()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/users')

    await authApi.getUserById(5)
    expect(getSpy).toHaveBeenCalledWith('/api/v1/users/5')

    await authApi.getUsersByCompany(2)
    expect(getSpy).toHaveBeenCalledWith('/api/v1/users/company/2')

    const userReq = {
      username: 'teacher1',
      email: 't1@mit.edu',
      password: 'secret',
      companyId: 2,
      access: 'TEACHER' as const,
    }
    await authApi.createUser(userReq)
    expect(postSpy).toHaveBeenCalledWith('/api/v1/users', userReq)

    await authApi.updateUser(5, {
      username: 'teacher1',
      email: 't1@mit.edu',
      companyId: 2,
      access: 'TEACHER',
    })
    expect(putSpy).toHaveBeenCalledWith('/api/v1/users/5', {
      username: 'teacher1',
      email: 't1@mit.edu',
      companyId: 2,
      access: 'TEACHER',
    })

    await authApi.deleteUser(5)
    expect(delSpy).toHaveBeenCalledWith('/api/v1/users/5')
  })

  it('calls token endpoint with grant_type=refresh_token for refreshWithKeycloak', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      access_token: 'fresh-tok',
      refresh_token: 'fresh-ref',
      expires_in: 300,
      token_type: 'Bearer',
    })

    const res = await authApi.refreshWithKeycloak('old-ref-123')
    expect(res.access_token).toBe('fresh-tok')
    const [url, body, opts] = postSpy.mock.calls[0]
    expect(url).toBe('/realms/gurukul/protocol/openid-connect/token')
    expect(body).toBeInstanceOf(URLSearchParams)
    expect((body as URLSearchParams).get('grant_type')).toBe('refresh_token')
    expect((body as URLSearchParams).get('refresh_token')).toBe('old-ref-123')
    expect((body as URLSearchParams).get('client_id')).toBe('gurukul-ui')
    expect(opts).toEqual({ skipAuth: true })
  })
})
