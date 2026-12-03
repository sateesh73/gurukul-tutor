import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { subscriptionApi } from './subscriptionApi'
import { SubscriptionsPage } from './SubscriptionsPage'

const mockUseAuth = vi.fn()

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}))

describe('SubscriptionsPage', () => {
  it('allows Gurukul Admin to create a platform product and view company subscriptions', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 1,
        username: 'sateesh',
        companyId: 1,
        isGurukulAdmin: true,
        isCompanyAdmin: true,
      },
    })

    vi.spyOn(subscriptionApi, 'getProducts').mockResolvedValue([
      {
        productId: 'p1',
        productCode: 'COURSE',
        name: 'Course Studio',
        description: 'Courses & lessons',
        monthlyPrice: 49,
        active: true,
      },
    ])
    vi.spyOn(subscriptionApi, 'getMyCompanySubscriptions').mockResolvedValue([])
    vi.spyOn(subscriptionApi, 'getMyStudentSubscriptions').mockResolvedValue([])
    vi.spyOn(subscriptionApi, 'getMyOrders').mockResolvedValue([])
    const createProductSpy = vi.spyOn(subscriptionApi, 'createProduct').mockResolvedValue({
      productId: 'p2',
      productCode: 'NOTES',
      name: 'Study Notes',
      description: 'Digital notes',
      monthlyPrice: 19,
      active: true,
    })

    const user = userEvent.setup()
    render(<SubscriptionsPage />)

    expect(await screen.findByText('Course Studio')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/product code/i), 'notes')
    await user.type(screen.getByLabelText(/product name/i), 'Study Notes')
    await user.type(screen.getByLabelText(/description/i), 'Digital notes')
    const priceInput = screen.getByLabelText(/monthly price/i)
    await user.clear(priceInput)
    await user.type(priceInput, '19')
    await user.click(screen.getByRole('button', { name: /create product/i }))

    await waitFor(() => {
      expect(createProductSpy).toHaveBeenCalledWith({
        productCode: 'NOTES',
        name: 'Study Notes',
        description: 'Digital notes',
        monthlyPrice: 19,
        active: true,
      })
    })
  })

  it('allows Company Admin to enroll company in an active product without showing Create Product form', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 10,
        username: 'oxford_admin',
        companyId: 2,
        isGurukulAdmin: false,
        isCompanyAdmin: true,
      },
    })

    vi.spyOn(subscriptionApi, 'getProducts').mockResolvedValue([
      {
        productId: 'p1',
        productCode: 'COURSE',
        name: 'Course Studio',
        description: 'Courses & lessons',
        monthlyPrice: 49,
        active: true,
      },
    ])
    vi.spyOn(subscriptionApi, 'getMyCompanySubscriptions').mockResolvedValue([])
    vi.spyOn(subscriptionApi, 'getMyStudentSubscriptions').mockResolvedValue([])
    vi.spyOn(subscriptionApi, 'getMyOrders').mockResolvedValue([])
    const enrollSpy = vi.spyOn(subscriptionApi, 'enrollCompanyProduct').mockResolvedValue({
      subscriptionId: 'sub1',
      companyId: 2,
      productCode: 'COURSE',
      status: 'ACTIVE',
      startDate: '2026-11-29T00:00:00',
      endDate: '2027-11-29T00:00:00',
    })

    const user = userEvent.setup()
    render(<SubscriptionsPage />)

    expect(await screen.findByText('Course Studio')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Create Product' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /enroll company/i }))
    await waitFor(() => {
      expect(enrollSpy).toHaveBeenCalledWith({ productCode: 'COURSE', durationDays: 365 })
    })
  })

  it('renders enrolled service cards for active company and student subscriptions', async () => {
    mockUseAuth.mockReturnValue({
      user: {
        userId: 12,
        username: 'student_nalanda',
        companyId: 2,
        isGurukulAdmin: false,
        isCompanyAdmin: false,
      },
    })

    vi.spyOn(subscriptionApi, 'getProducts').mockResolvedValue([
      {
        productId: 'p1',
        productCode: 'COURSE',
        name: 'Course Studio',
        description: 'Courses & lessons',
        monthlyPrice: 49,
        active: true,
      },
    ])
    vi.spyOn(subscriptionApi, 'getMyCompanySubscriptions').mockResolvedValue([
      {
        subscriptionId: 'cs1',
        companyId: 2,
        productCode: 'COURSE',
        status: 'ACTIVE',
        startDate: '2026-11-29T00:00:00',
        endDate: '2027-11-29T00:00:00',
      },
    ])
    vi.spyOn(subscriptionApi, 'getMyStudentSubscriptions').mockResolvedValue([
      {
        subscriptionId: 'ss1',
        userId: '12',
        companyId: 2,
        productCode: 'COURSE',
        activePackage: 'GOLD',
        purchasedItemIds: ['c1'],
        status: 'ACTIVE',
      },
    ])
    vi.spyOn(subscriptionApi, 'getMyOrders').mockResolvedValue([])

    render(<SubscriptionsPage />)

    expect(await screen.findByText('Enrolled Services & Active Plans')).toBeInTheDocument()
    expect(screen.getByText('2 enrolled')).toBeInTheDocument()
    expect(screen.getByText('Institution Plan')).toBeInTheDocument()
    expect(screen.getByText('GOLD Package')).toBeInTheDocument()
  })
})
