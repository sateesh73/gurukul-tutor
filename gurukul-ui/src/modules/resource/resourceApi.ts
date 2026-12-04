import { apiClient } from '../../shared/api/apiClient'
import type { SubscriptionPackage } from '../subscription/types'
import type { ResourceToolDto, ToolType, UpsertResourceToolRequest } from './types'

/**
 * Resource & Tools microservice API module (resource-service :8044 via gatway-service :8080).
 */
export const resourceApi = {
  getResources: (params?: { toolType?: ToolType; subscriptionPackage?: SubscriptionPackage }) => {
    const query = new URLSearchParams()
    if (params?.toolType) query.set('toolType', params.toolType)
    if (params?.subscriptionPackage) query.set('subscriptionPackage', params.subscriptionPackage)
    const qs = query.toString()
    return apiClient.get<ResourceToolDto[]>(`/api/v1/resources${qs ? `?${qs}` : ''}`)
  },

  getResourceById: (resourceId: string) =>
    apiClient.get<ResourceToolDto>(`/api/v1/resources/${encodeURIComponent(resourceId)}`),

  createResource: (req: UpsertResourceToolRequest) =>
    apiClient.post<ResourceToolDto>('/api/v1/resources', req),

  updateResource: (resourceId: string, req: UpsertResourceToolRequest) =>
    apiClient.put<ResourceToolDto>(`/api/v1/resources/${encodeURIComponent(resourceId)}`, req),

  deleteResource: (resourceId: string) =>
    apiClient.delete<void>(`/api/v1/resources/${encodeURIComponent(resourceId)}`),
}
