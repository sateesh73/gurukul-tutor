import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { useAuth } from '../auth/AuthContext'
import { EnrolledServicesSection } from './EnrolledServicesSection'
import { subscriptionApi } from './subscriptionApi'
import type {
  CheckoutOrderDto,
  CompanySubscriptionDto,
  ProductDto,
  PurchaseOrderDto,
  StudentSubscriptionDto,
  SubscriptionPackage,
} from './types'

export function SubscriptionsPage() {
  const { user } = useAuth()
  const isGurukulAdmin = Boolean(user?.isGurukulAdmin)
  const isCompanyAdmin = Boolean(user?.isCompanyAdmin)

  const [products, setProducts] = useState<ProductDto[]>([])
  const [companySubs, setCompanySubs] = useState<CompanySubscriptionDto[]>([])
  const [studentSubs, setStudentSubs] = useState<StudentSubscriptionDto[]>([])
  const [orders, setOrders] = useState<PurchaseOrderDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  // Gurukul Admin product form state
  const [editingCode, setEditingCode] = useState<string | null>(null)
  const [productCode, setProductCode] = useState('')
  const [productName, setProductName] = useState('')
  const [productDesc, setProductDesc] = useState('')
  const [monthlyPrice, setMonthlyPrice] = useState('49.00')
  const [productActive, setProductActive] = useState(true)
  const [savingProduct, setSavingProduct] = useState(false)

  // Gurukul Admin company lookup state
  const [adminCompanyId, setAdminCompanyId] = useState(String(user?.companyId ?? 1))

  // Student package subscription form
  const [pkgProductCode, setPkgProductCode] = useState('COURSE')
  const [pkgTier, setPkgTier] = useState<SubscriptionPackage>('GOLD')
  const [pkgDays, setPkgDays] = useState('30')
  const [paymentMethod, setPaymentMethod] = useState('CARD')
  const [pendingCheckout, setPendingCheckout] = useState<CheckoutOrderDto | null>(null)
  const [subscribingPkg, setSubscribingPkg] = useState(false)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [prodList, myCompanySubs, myStudentSubs, myOrders] = await Promise.all([
        subscriptionApi.getProducts(),
        subscriptionApi.getMyCompanySubscriptions().catch(() => []),
        subscriptionApi.getMyStudentSubscriptions().catch(() => []),
        subscriptionApi.getMyOrders().catch(() => []),
      ])
      setProducts(prodList)
      setCompanySubs(myCompanySubs)
      setStudentSubs(myStudentSubs)
      setOrders(myOrders)
      if (prodList.length > 0 && !prodList.some((p) => p.productCode === pkgProductCode)) {
        setPkgProductCode(prodList[0].productCode)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load subscription data')
    } finally {
      setLoading(false)
    }
  }, [pkgProductCode])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const resetProductForm = () => {
    setEditingCode(null)
    setProductCode('')
    setProductName('')
    setProductDesc('')
    setMonthlyPrice('49.00')
    setProductActive(true)
  }

  const handleSaveProduct = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSavingProduct(true)
    try {
      const payload = {
        productCode: productCode.trim().toUpperCase(),
        name: productName.trim(),
        description: productDesc.trim(),
        monthlyPrice: Number(monthlyPrice),
        active: productActive,
      }
      if (editingCode) {
        await subscriptionApi.updateProduct(editingCode, payload)
        setNotice(`Updated product ${editingCode}.`)
      } else {
        await subscriptionApi.createProduct(payload)
        setNotice(`Created product ${payload.productCode}.`)
      }
      resetProductForm()
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save product')
    } finally {
      setSavingProduct(false)
    }
  }

  const handleEditProduct = (product: ProductDto) => {
    setEditingCode(product.productCode)
    setProductCode(product.productCode)
    setProductName(product.name)
    setProductDesc(product.description || '')
    setMonthlyPrice(String(product.monthlyPrice))
    setProductActive(product.active)
  }

  const handleEnrollCompany = async (code: string) => {
    setError(null)
    setNotice(null)
    try {
      await subscriptionApi.enrollCompanyProduct({ productCode: code, durationDays: 365 })
      setNotice(`Enrolled company in ${code} for 365 days.`)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to enroll company in product')
    }
  }

  const handleAdminLookupCompany = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    const id = Number(adminCompanyId)
    if (!Number.isFinite(id) || id <= 0) return
    try {
      const list = await subscriptionApi.adminGetCompanySubscriptions(id)
      setCompanySubs(list)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load company subscriptions')
    }
  }

  const handleAdminCancelCompany = async (companyId: number, code: string) => {
    setError(null)
    setNotice(null)
    try {
      await subscriptionApi.adminCancelCompanyProduct(companyId, code)
      setNotice(`Cancelled ${code} subscription for company #${companyId}.`)
      const list = await subscriptionApi.adminGetCompanySubscriptions(companyId)
      setCompanySubs(list)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to cancel company subscription')
    }
  }

  const handleSubscribePackage = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSubscribingPkg(true)
    try {
      const checkout = await subscriptionApi.createCheckout({
        productCode: pkgProductCode,
        subscriptionPackage: pkgTier,
        durationDays: Number(pkgDays) || 30,
        paymentMethod,
      })
      setPendingCheckout(checkout)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to start checkout')
    } finally {
      setSubscribingPkg(false)
    }
  }

  const handleConfirmCheckout = async () => {
    if (!pendingCheckout) return
    setError(null)
    setNotice(null)
    setSubscribingPkg(true)
    try {
      const ref = `${pendingCheckout.paymentMethod}-${Date.now().toString().slice(-6)}`
      const confirmed = await subscriptionApi.confirmCheckout(pendingCheckout.orderId, ref)
      setPendingCheckout(null)
      setNotice(
        `Payment confirmed (${confirmed.invoiceNumber}). Activated ${confirmed.subscriptionPackage} for ${confirmed.productCode}.`,
      )
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Payment confirmation failed')
    } finally {
      setSubscribingPkg(false)
    }
  }

  const handleCancelStudentPackage = async (code: string) => {
    setError(null)
    setNotice(null)
    try {
      await subscriptionApi.cancelStudentPackage(code)
      setNotice(`Cancelled ${code} package subscription.`)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to cancel package')
    }
  }

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Products &amp; Subscriptions</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">
            Platform Products &amp; Plans
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Manage platform products, B2B company enrollments, and student package subscriptions.
          </p>
        </div>
        <Button variant="outline" onClick={loadData} disabled={loading}>
          {loading ? 'Refreshing...' : 'Refresh'}
        </Button>
      </div>

      {error && (
        <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-lg bg-success-container px-4 py-3 text-xs font-medium text-ink">
          {notice}
        </div>
      )}

      {/* Summary KPI Strip */}
      <div className="grid gap-4 sm:grid-cols-3">
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Active Enrollments</p>
          <p className="mt-1.5 font-display text-2xl font-bold tabular-nums text-ink">
            {companySubs.filter((s) => s.status === 'ACTIVE').length +
              studentSubs.filter((s) => s.status === 'ACTIVE').length}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Available Products</p>
          <p className="mt-1.5 font-display text-2xl font-bold tabular-nums text-ink">
            {products.filter((p) => p.active).length}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Recent Orders</p>
          <p className="mt-1.5 font-display text-2xl font-bold tabular-nums text-ink">
            {orders.length}
          </p>
        </Card>
      </div>

      {/* Enrolled Services Cards */}
      <EnrolledServicesSection
        products={products}
        companySubs={companySubs}
        studentSubs={studentSubs}
        loading={loading}
        onCancelPackage={handleCancelStudentPackage}
      />

      {/* Platform Products Card Grid + Create/Edit Form */}
      <div className="grid gap-6 lg:grid-cols-3">
        <div className={isGurukulAdmin ? 'lg:col-span-2 space-y-4' : 'lg:col-span-3 space-y-4'}>
          <div className="flex items-center justify-between">
            <div>
              <h2 className="font-display text-lg font-semibold text-ink">Platform Products</h2>
              <p className="text-xs text-ink-muted">
                Explore modular learning services available for institutions and students.
              </p>
            </div>
            <span className="font-mono text-xs text-ink-muted">{products.length} products</span>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            {products.map((p) => {
              const isCompanyEnrolled = companySubs.some(
                (s) => s.productCode === p.productCode && s.status === 'ACTIVE',
              )
              return (
                <Card
                  key={p.productId || p.productCode}
                  className="flex flex-col justify-between gap-4 hover:border-brand/40 transition-colors"
                >
                  <div className="space-y-3">
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex items-center gap-2.5">
                        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-surface-container font-mono text-xs font-bold text-ink">
                          {p.productCode.slice(0, 3)}
                        </div>
                        <div>
                          <h3 className="font-display text-base font-bold text-ink">{p.name}</h3>
                          <p className="font-mono text-[11px] text-ink-muted">{p.productCode}</p>
                        </div>
                      </div>
                      <Badge tone={p.active ? 'success' : 'warning'}>
                        {p.active ? 'Active' : 'Inactive'}
                      </Badge>
                    </div>

                    {p.description && (
                      <p className="text-xs text-ink-muted leading-relaxed">{p.description}</p>
                    )}
                  </div>

                  <div className="border-t border-outline-variant/40 pt-3 flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <span className="font-display text-xl font-bold tabular-nums text-ink">
                        ${Number(p.monthlyPrice).toFixed(2)}
                      </span>
                      <span className="text-xs text-ink-muted">/mo</span>
                    </div>
                    <div className="flex items-center gap-2">
                      {isGurukulAdmin && (
                        <Button
                          type="button"
                          variant="ghost"
                          className="px-2.5 py-1 text-xs"
                          onClick={() => handleEditProduct(p)}
                        >
                          Edit
                        </Button>
                      )}
                      {isCompanyAdmin && p.active && (
                        <Button
                          type="button"
                          variant={isCompanyEnrolled ? 'ghost' : 'outline'}
                          className="px-3 py-1.5 text-xs"
                          onClick={() => handleEnrollCompany(p.productCode)}
                        >
                          {isCompanyEnrolled ? 'Renew (+1 yr)' : 'Enroll Company'}
                        </Button>
                      )}
                    </div>
                  </div>
                </Card>
              )
            })}
            {!loading && products.length === 0 && (
              <Card tone="low" className="sm:col-span-2 py-8 text-center text-sm text-ink-muted">
                No products configured yet.
              </Card>
            )}
          </div>
        </div>

        {isGurukulAdmin && (
          <Card>
            <h2 className="font-display text-lg font-semibold text-ink">
              {editingCode ? `Edit Product ${editingCode}` : 'Create Product'}
            </h2>
            <p className="mt-1 text-xs text-ink-muted">
              Only Gurukul Admin can create or update platform products and pricing.
            </p>
            <form onSubmit={handleSaveProduct} className="mt-5 space-y-4">
              <Input
                label="Product Code"
                placeholder="e.g. COURSE"
                value={productCode}
                onChange={(e) => setProductCode(e.target.value)}
                disabled={Boolean(editingCode)}
                required
              />
              <Input
                label="Product Name"
                placeholder="e.g. Course Studio"
                value={productName}
                onChange={(e) => setProductName(e.target.value)}
                required
              />
              <Input
                label="Description"
                placeholder="Full LMS course builder & lessons"
                value={productDesc}
                onChange={(e) => setProductDesc(e.target.value)}
              />
              <Input
                label="Monthly Price (USD)"
                type="number"
                step="0.01"
                min="0"
                value={monthlyPrice}
                onChange={(e) => setMonthlyPrice(e.target.value)}
                required
              />
              <label className="flex items-center gap-2 text-xs font-medium text-ink">
                <input
                  type="checkbox"
                  checked={productActive}
                  onChange={(e) => setProductActive(e.target.checked)}
                />
                Product is active for enrollment
              </label>
              <div className="flex gap-2">
                <Button type="submit" className="flex-1" disabled={savingProduct}>
                  {savingProduct ? 'Saving...' : editingCode ? 'Update Product' : 'Create Product'}
                </Button>
                {editingCode && (
                  <Button type="button" variant="outline" onClick={resetProductForm}>
                    Cancel
                  </Button>
                )}
              </div>
            </form>
          </Card>
        )}
      </div>

      {/* Company Subscriptions */}
      <Card className="overflow-hidden p-0">
        <div className="px-6 py-4 border-b border-outline-variant/60 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="font-display text-lg font-semibold text-ink">Company Product Subscriptions</h2>
            <p className="text-xs text-ink-muted">
              Companies must acquire a product before students can enroll under that product.
            </p>
          </div>
          {isGurukulAdmin && (
            <form onSubmit={handleAdminLookupCompany} className="flex items-end gap-2">
              <Input
                label="Inspect Company ID"
                type="number"
                min="1"
                value={adminCompanyId}
                onChange={(e) => setAdminCompanyId(e.target.value)}
                className="w-28"
              />
              <Button type="submit" variant="outline">
                Load
              </Button>
            </form>
          )}
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
              <tr>
                <th className="px-6 py-3">Company</th>
                <th className="px-6 py-3">Product</th>
                <th className="px-6 py-3">Status</th>
                <th className="px-6 py-3">Period</th>
                {isGurukulAdmin && <th className="px-6 py-3 text-right">Admin Action</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/40">
              {companySubs.map((sub) => (
                <tr key={sub.subscriptionId} className="hover:bg-surface-low/50 transition-colors">
                  <td className="px-6 py-3.5 font-mono text-xs">#{sub.companyId}</td>
                  <td className="px-6 py-3.5 font-mono text-xs font-semibold">{sub.productCode}</td>
                  <td className="px-6 py-3.5">
                    <Badge tone={sub.status === 'ACTIVE' ? 'success' : 'warning'}>{sub.status}</Badge>
                  </td>
                  <td className="px-6 py-3.5 text-xs text-ink-muted">
                    {sub.startDate?.slice(0, 10)} → {sub.endDate?.slice(0, 10)}
                  </td>
                  {isGurukulAdmin && (
                    <td className="px-6 py-3.5 text-right">
                      {sub.status === 'ACTIVE' && (
                        <Button
                          type="button"
                          variant="ghost"
                          className="px-2.5 py-1 text-xs text-danger"
                          onClick={() => handleAdminCancelCompany(sub.companyId, sub.productCode)}
                        >
                          Cancel
                        </Button>
                      )}
                    </td>
                  )}
                </tr>
              ))}
              {!loading && companySubs.length === 0 && (
                <tr>
                  <td colSpan={isGurukulAdmin ? 5 : 4} className="px-6 py-8 text-center text-ink-muted">
                    No company product subscriptions found.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </Card>

      {/* Recent Orders & Subscribe Package */}
      <div className="grid gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-2 space-y-5">
          <div>
            <h2 className="font-display text-lg font-semibold text-ink">Order History</h2>
            <p className="text-xs text-ink-muted">
              Recent subscription purchases and institutional renewals.
            </p>
          </div>
          {orders.length > 0 ? (
            <div className="divide-y divide-outline-variant/40">
              {orders.slice(0, 8).map((o) => (
                <div
                  key={o.orderId}
                  className="flex flex-wrap items-center justify-between gap-3 py-3 text-xs"
                >
                  <div className="flex items-center gap-2.5">
                    <Badge tone="neutral">{o.productCode}</Badge>
                    <span className="font-medium text-ink">{o.subscriptionType}</span>
                  </div>
                  <span className="font-mono font-semibold text-ink">
                    ${Number(o.amount).toFixed(2)}
                  </span>
                </div>
              ))}
            </div>
          ) : (
            <p className="text-sm text-ink-muted">No orders recorded yet.</p>
          )}
        </Card>

        <Card>
          <h2 className="font-display text-lg font-semibold text-ink">Subscribe to Package</h2>
          <p className="mt-1 text-xs text-ink-muted">
            Enroll in a tiered learning package under an active company product.
          </p>
          <form onSubmit={handleSubscribePackage} className="mt-5 space-y-4">
            <Input
              label="Product Code"
              value={pkgProductCode}
              onChange={(e) => setPkgProductCode(e.target.value)}
              required
            />
            <Select
              label="Package Tier"
              value={pkgTier}
              onChange={(e) => setPkgTier(e.target.value as SubscriptionPackage)}
            >
              <option value="SILVER">SILVER</option>
              <option value="GOLD">GOLD</option>
              <option value="PLATINUM">PLATINUM</option>
            </Select>
            <Input
              label="Duration (Days)"
              type="number"
              min="1"
              value={pkgDays}
              onChange={(e) => setPkgDays(e.target.value)}
              required
            />
            <Select
              label="Payment Method"
              value={paymentMethod}
              onChange={(e) => setPaymentMethod(e.target.value)}
            >
              <option value="CARD">Credit / Debit Card</option>
              <option value="UPI">UPI Instant Pay</option>
              <option value="NETBANKING">NetBanking / Invoice</option>
            </Select>
            {pendingCheckout ? (
              <div className="rounded-xl border border-brand/40 bg-surface-low p-3.5 space-y-2.5 text-xs">
                <div className="flex items-center justify-between font-semibold text-ink">
                  <span>Checkout Summary ({pendingCheckout.invoiceNumber})</span>
                  <span className="font-mono text-sm">
                    ${Number(pendingCheckout.amount).toFixed(2)}
                  </span>
                </div>
                <p className="text-ink-muted">
                  {pendingCheckout.productCode} · {pendingCheckout.subscriptionPackage} ·{' '}
                  {pendingCheckout.durationDays} days via {pendingCheckout.paymentMethod}
                </p>
                <div className="flex gap-2">
                  <Button
                    type="button"
                    className="flex-1"
                    disabled={subscribingPkg}
                    onClick={() => void handleConfirmCheckout()}
                  >
                    {subscribingPkg ? 'Processing...' : 'Pay & Activate'}
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    disabled={subscribingPkg}
                    onClick={() => setPendingCheckout(null)}
                  >
                    Cancel
                  </Button>
                </div>
              </div>
            ) : (
              <Button type="submit" className="w-full" disabled={subscribingPkg}>
                {subscribingPkg ? 'Preparing Checkout...' : 'Proceed to Checkout'}
              </Button>
            )}
          </form>
        </Card>
      </div>
    </div>
  )
}
