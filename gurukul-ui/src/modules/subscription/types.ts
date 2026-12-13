export type SubscriptionStatus = 'ACTIVE' | 'CANCELLED' | 'EXPIRED'

export type SubscriptionPackage = 'NONE' | 'SILVER' | 'GOLD' | 'PLATINUM'

export interface ProductDto {
  productId: string
  productCode: string
  name: string
  description: string
  monthlyPrice: number
  active: boolean
  createdAt?: string
  updatedAt?: string
}

export interface CreateProductRequest {
  productCode: string
  name: string
  description: string
  monthlyPrice: number
  active: boolean
}

export interface CompanySubscriptionDto {
  subscriptionId: string
  companyId: number
  productCode: string
  status: SubscriptionStatus
  startDate: string
  endDate: string
  createdAt?: string
  updatedAt?: string
}

export interface EnrollCompanyProductRequest {
  productCode: string
  durationDays?: number
}

export interface StudentSubscriptionDto {
  subscriptionId: string
  userId: string
  companyId: number
  productCode: string
  activePackage: SubscriptionPackage
  status: SubscriptionStatus
  packageStartDate?: string
  packageEndDate?: string
  purchasedItemIds: string[]
  createdAt?: string
  updatedAt?: string
}

export interface StudentSubscribePackageRequest {
  productCode: string
  subscriptionPackage: SubscriptionPackage
  durationDays?: number
}

export interface StudentPurchaseItemRequest {
  productCode: string
  itemId: string
  amount: number
}

export interface PurchaseOrderDto {
  orderId: string
  userId: string
  companyId: number
  subscriptionType: string
  productCode: string
  referenceId: string
  amount: number
  status: string
  createdAt: string
}

export interface AccessCheckResponse {
  productCode: string
  itemId: string
  hasAccess: boolean
}

export interface CreateCheckoutRequest {
  productCode: string
  subscriptionPackage: SubscriptionPackage
  durationDays: number
  paymentMethod?: string
}

export interface CheckoutOrderDto {
  orderId: string
  productCode: string
  subscriptionPackage: string
  durationDays: number
  amount: number
  paymentMethod: string
  status: string
  invoiceNumber: string
  createdAt: string
}
