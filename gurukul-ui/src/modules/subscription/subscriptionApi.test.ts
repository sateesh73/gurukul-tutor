import { describe, expect, it, vi } from 'vitest'
import { apiClient } from '../../shared/api/apiClient'
import { subscriptionApi } from './subscriptionApi'

describe('subscriptionApi', () => {
  it('calls product endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue([])
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({})

    await subscriptionApi.getProducts()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/products')

    const req = {
      productCode: 'COURSE',
      name: 'Course Studio',
      description: 'LMS',
      monthlyPrice: 99,
      active: true,
    }
    await subscriptionApi.createProduct(req)
    expect(postSpy).toHaveBeenCalledWith('/api/v1/products', req)

    await subscriptionApi.updateProduct('COURSE', req)
    expect(putSpy).toHaveBeenCalledWith('/api/v1/products/COURSE', req)
  })

  it('calls company and student subscription endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue([])
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue({})

    await subscriptionApi.enrollCompanyProduct({ productCode: 'COURSE', durationDays: 365 })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/subscriptions/companies/enroll', {
      productCode: 'COURSE',
      durationDays: 365,
    })

    await subscriptionApi.getMyCompanySubscriptions()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/subscriptions/companies/me')

    await subscriptionApi.adminGetCompanySubscriptions(2)
    expect(getSpy).toHaveBeenCalledWith('/api/v1/subscriptions/admin/companies/2')

    await subscriptionApi.adminCancelCompanyProduct(2, 'COURSE')
    expect(delSpy).toHaveBeenCalledWith('/api/v1/subscriptions/admin/companies/2/products/COURSE')

    await subscriptionApi.subscribeStudentPackage({
      productCode: 'COURSE',
      subscriptionPackage: 'GOLD',
      durationDays: 30,
    })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/subscriptions/students/packages', {
      productCode: 'COURSE',
      subscriptionPackage: 'GOLD',
      durationDays: 30,
    })

    await subscriptionApi.cancelStudentPackage('COURSE')
    expect(delSpy).toHaveBeenCalledWith('/api/v1/subscriptions/students/products/COURSE/package')

    await subscriptionApi.getMyOrders()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/subscriptions/me/orders')
  })
})
