import { apiClient } from '../../shared/api/apiClient'
import type {
  AccessCheckResponse,
  CheckoutOrderDto,
  CompanySubscriptionDto,
  CreateCheckoutRequest,
  CreateProductRequest,
  EnrollCompanyProductRequest,
  ProductDto,
  PurchaseOrderDto,
  StudentPurchaseItemRequest,
  StudentSubscribePackageRequest,
  StudentSubscriptionDto,
  SubscriptionPackage,
} from './types'

/**
 * Subscription & Product microservice API module (subscription-service :8042).
 */
export const subscriptionApi = {
  // --- Products ---
  getProducts: () => apiClient.get<ProductDto[]>('/api/v1/products'),

  createProduct: (req: CreateProductRequest) =>
    apiClient.post<ProductDto>('/api/v1/products', req),

  updateProduct: (productCode: string, req: CreateProductRequest) =>
    apiClient.put<ProductDto>(`/api/v1/products/${encodeURIComponent(productCode)}`, req),

  // --- Company (B2B) Subscriptions ---
  enrollCompanyProduct: (req: EnrollCompanyProductRequest) =>
    apiClient.post<CompanySubscriptionDto>('/api/v1/subscriptions/companies/enroll', req),

  getMyCompanySubscriptions: () =>
    apiClient.get<CompanySubscriptionDto[]>('/api/v1/subscriptions/companies/me'),

  isMyCompanyProductActive: (productCode: string) =>
    apiClient.get<{ companyId: number; productCode: string; active: boolean }>(
      `/api/v1/subscriptions/companies/me/products/${encodeURIComponent(productCode)}/active`,
    ),

  adminGetCompanySubscriptions: (companyId: number) =>
    apiClient.get<CompanySubscriptionDto[]>(`/api/v1/subscriptions/admin/companies/${companyId}`),

  adminCancelCompanyProduct: (companyId: number, productCode: string) =>
    apiClient.delete<CompanySubscriptionDto>(
      `/api/v1/subscriptions/admin/companies/${companyId}/products/${encodeURIComponent(productCode)}`,
    ),

  // --- Student (B2C) Subscriptions & Orders ---
  getMyStudentSubscriptions: () =>
    apiClient.get<StudentSubscriptionDto[]>('/api/v1/subscriptions/students/me'),

  subscribeStudentPackage: (req: StudentSubscribePackageRequest) =>
    apiClient.post<StudentSubscriptionDto>('/api/v1/subscriptions/students/packages', req),

  purchaseStudentItem: (req: StudentPurchaseItemRequest) =>
    apiClient.post<StudentSubscriptionDto>('/api/v1/subscriptions/students/items', req),

  cancelStudentPackage: (productCode: string) =>
    apiClient.delete<StudentSubscriptionDto>(
      `/api/v1/subscriptions/students/products/${encodeURIComponent(productCode)}/package`,
    ),

  checkStudentItemAccess: (
    productCode: string,
    itemId: string,
    itemPackage: SubscriptionPackage = 'NONE',
  ) =>
    apiClient.get<AccessCheckResponse>(
      `/api/v1/subscriptions/students/me/products/${encodeURIComponent(productCode)}/items/${encodeURIComponent(itemId)}/access?itemPackage=${itemPackage}`,
    ),

  getMyOrders: () => apiClient.get<PurchaseOrderDto[]>('/api/v1/subscriptions/me/orders'),

  createCheckout: (req: CreateCheckoutRequest) =>
    apiClient.post<CheckoutOrderDto>('/api/v1/subscriptions/checkout', req),

  confirmCheckout: (orderId: string, paymentReference?: string) =>
    apiClient.post<CheckoutOrderDto>(
      `/api/v1/subscriptions/checkout/${encodeURIComponent(orderId)}/confirm`,
      paymentReference ? { paymentReference } : {},
    ),
}
