import { apiClient } from '../../shared/api/apiClient'
import type {
  AccessRole,
  AuditLogDto,
  CompanyDto,
  ContextSwitchResponse,
  CreateCompanyRequest,
  CreateUserRequest,
  OnboardingRequestDto,
  UpdateUserRequest,
  UserDto,
} from './types'

export interface KeycloakTokenResponse {
  access_token: string
  refresh_token?: string
  expires_in: number
  token_type: string
}

function buildTokenForm(extra: Record<string, string>): URLSearchParams {
  const params = new URLSearchParams({
    client_id: import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'gurukul-ui',
    ...extra,
  })
  const clientSecret = import.meta.env.VITE_KEYCLOAK_CLIENT_SECRET
  if (clientSecret) {
    params.set('client_secret', clientSecret)
  }
  return params
}

/**
 * Auth & Identity microservice API module (auth-service :8040 + Keycloak :8081).
 */
export const authApi = {
  loginWithKeycloak: (username: string, password: string) => {
    const realm = import.meta.env.VITE_KEYCLOAK_REALM || 'gurukul'
    return apiClient.post<KeycloakTokenResponse>(
      `/realms/${realm}/protocol/openid-connect/token`,
      buildTokenForm({ grant_type: 'password', username, password }),
      { skipAuth: true },
    )
  },

  refreshWithKeycloak: (refreshToken: string) => {
    const realm = import.meta.env.VITE_KEYCLOAK_REALM || 'gurukul'
    return apiClient.post<KeycloakTokenResponse>(
      `/realms/${realm}/protocol/openid-connect/token`,
      buildTokenForm({ grant_type: 'refresh_token', refresh_token: refreshToken }),
      { skipAuth: true },
    )
  },

  getMe: () => apiClient.get<UserDto>('/api/v1/auth/me'),

  getCompanies: () => apiClient.get<CompanyDto[]>('/api/v1/companies'),

  getCompaniesForSwitcher: () =>
    apiClient.get<CompanyDto[]>('/api/v1/companies', { skipCompanyContext: true }),

  switchCompanyContext: (companyId: number, targetAccess?: AccessRole) =>
    apiClient.post<ContextSwitchResponse>('/api/v1/auth/context-switch', {
      companyId,
      ...(targetAccess ? { targetAccess } : {}),
    }),

  resetCompanyContext: () =>
    apiClient.delete<ContextSwitchResponse>('/api/v1/auth/context-switch'),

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

  updateUser: (id: number, req: UpdateUserRequest) =>
    apiClient.put<UserDto>(`/api/v1/users/${id}`, req),

  deleteUser: (id: number) => apiClient.delete<void>(`/api/v1/users/${id}`),

  getAuditLogs: (limit = 25) =>
    apiClient.get<AuditLogDto[]>(`/api/v1/audit-logs?limit=${limit}`),

  submitOnboardingRequest: (institutionName: string, contactEmail: string) =>
    apiClient.post<OnboardingRequestDto>(
      '/api/v1/auth/onboarding-requests',
      { institutionName, contactEmail },
      { skipAuth: true },
    ),

  getOnboardingRequests: () =>
    apiClient.get<OnboardingRequestDto[]>('/api/v1/auth/onboarding-requests'),

  approveOnboardingRequest: (id: number) =>
    apiClient.post<OnboardingRequestDto>(`/api/v1/auth/onboarding-requests/${id}/approve`, {}),

  rejectOnboardingRequest: (id: number) =>
    apiClient.post<OnboardingRequestDto>(`/api/v1/auth/onboarding-requests/${id}/reject`, {}),

  forgotPassword: (emailOrUsername: string) =>
    apiClient.post<{ message: string }>(
      '/api/v1/auth/forgot-password',
      { emailOrUsername },
      { skipAuth: true },
    ),

  resetPassword: (token: string, newPassword: string) =>
    apiClient.post<{ message: string }>(
      '/api/v1/auth/reset-password',
      { token, newPassword },
      { skipAuth: true },
    ),
}
