import { apiClient } from '../../shared/api/apiClient'
import type { CompanyDto, CreateCompanyRequest, CreateUserRequest, UserDto } from './types'

interface KeycloakTokenResponse {
  access_token: string
  refresh_token?: string
  expires_in: number
  token_type: string
}

/**
 * Auth & Identity microservice API module (auth-service :8040 + Keycloak :8081).
 */
export const authApi = {
  loginWithKeycloak: (username: string, password: string) => {
    const params = new URLSearchParams({
      grant_type: 'password',
      client_id: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'gurukul-ui',
      username,
      password,
    })
    const clientSecret = import.meta.env.VITE_KEYCLOAK_CLIENT_SECRET
    if (clientSecret) {
      params.set('client_secret', clientSecret)
    }
    const realm = import.meta.env.VITE_KEYCLOAK_REALM || 'gurukul'
    return apiClient.post<KeycloakTokenResponse>(
      `/realms/${realm}/protocol/openid-connect/token`,
      params,
      { skipAuth: true },
    )
  },

  getMe: () => apiClient.get<UserDto>('/api/v1/auth/me'),

  getCompanies: () => apiClient.get<CompanyDto[]>('/api/v1/companies'),

  createCompany: (req: CreateCompanyRequest) =>
    apiClient.post<CompanyDto>('/api/v1/companies', req),

  updateCompany: (id: number, req: CreateCompanyRequest) =>
    apiClient.put<CompanyDto>(`/api/v1/companies/${id}`, req),

  deleteCompany: (id: number) =>
    apiClient.delete<void>(`/api/v1/companies/${id}`),

  getUsers: () => apiClient.get<UserDto[]>('/api/v1/users'),

  getUserById: (id: number) => apiClient.get<UserDto>(`/api/v1/users/${id}`),

  getUsersByCompany: (companyId: number) =>
    apiClient.get<UserDto[]>(`/api/v1/users/company/${companyId}`),

  createUser: (req: CreateUserRequest) => apiClient.post<UserDto>('/api/v1/users', req),

  updateUser: (id: number, req: CreateUserRequest) =>
    apiClient.put<UserDto>(`/api/v1/users/${id}`, req),

  deleteUser: (id: number) => apiClient.delete<void>(`/api/v1/users/${id}`),
}
