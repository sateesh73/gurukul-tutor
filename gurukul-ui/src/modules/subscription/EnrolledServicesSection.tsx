import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import type {
  CompanySubscriptionDto,
  ProductDto,
  StudentSubscriptionDto,
} from './types'

interface EnrolledServicesSectionProps {
  products: ProductDto[]
  companySubs: CompanySubscriptionDto[]
  studentSubs: StudentSubscriptionDto[]
  loading?: boolean
  onCancelPackage?: (productCode: string) => void
  title?: string
  subtitle?: string
}

export function EnrolledServicesSection({
  products,
  companySubs,
  studentSubs,
  loading = false,
  onCancelPackage,
  title = 'Enrolled Services & Active Plans',
  subtitle = 'Services and learning packages currently active for your account and institution.',
}: EnrolledServicesSectionProps) {
  const productMap = new Map(products.map((p) => [p.productCode, p]))

  const hasEnrollments = companySubs.length > 0 || studentSubs.length > 0

  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="font-display text-lg font-semibold text-ink">{title}</h2>
          <p className="text-xs text-ink-muted">{subtitle}</p>
        </div>
        <Badge tone={hasEnrollments ? 'success' : 'neutral'}>
          {companySubs.length + studentSubs.length} enrolled
        </Badge>
      </div>

      {!loading && !hasEnrollments ? (
        <Card tone="low" className="flex flex-wrap items-center justify-between gap-4 py-6">
          <div className="space-y-1">
            <p className="text-sm font-semibold text-ink">No active service enrollments yet</p>
            <p className="text-xs text-ink-muted">
              Enroll your institution in a platform product or subscribe to a student learning package below.
            </p>
          </div>
          <Badge tone="neutral">Ready to enroll</Badge>
        </Card>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {companySubs.map((sub) => {
            const product = productMap.get(sub.productCode)
            return (
              <Card
                key={`company-${sub.subscriptionId}`}
                className="flex flex-col justify-between gap-4 border-l-4 border-l-brand"
              >
                <div className="space-y-2.5">
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-brand-container text-white font-mono text-xs font-bold">
                        {sub.productCode.slice(0, 3)}
                      </div>
                      <div className="min-w-0">
                        <p className="font-display text-sm font-bold text-ink truncate">
                          {product?.name || sub.productCode}
                        </p>
                        <p className="font-mono text-[11px] text-ink-muted">{sub.productCode}</p>
                      </div>
                    </div>
                    <Badge tone={sub.status === 'ACTIVE' ? 'success' : 'warning'}>
                      {sub.status}
                    </Badge>
                  </div>

                  {product?.description && (
                    <p className="text-xs text-ink-muted line-clamp-2">{product.description}</p>
                  )}
                </div>

                <div className="border-t border-outline-variant/40 pt-3 flex items-center justify-between text-xs">
                  <span className="font-medium text-ink-muted">Institution Plan</span>
                  <span className="font-mono text-[11px] text-ink-muted">
                    {sub.startDate?.slice(0, 10)} → {sub.endDate?.slice(0, 10)}
                  </span>
                </div>
              </Card>
            )
          })}

          {studentSubs.map((sub) => {
            const product = productMap.get(sub.productCode)
            return (
              <Card
                key={`student-${sub.subscriptionId}`}
                className="flex flex-col justify-between gap-4 border-l-4 border-l-success"
              >
                <div className="space-y-2.5">
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-tertiary-container text-on-tertiary-container font-mono text-xs font-bold">
                        {sub.productCode.slice(0, 3)}
                      </div>
                      <div className="min-w-0">
                        <p className="font-display text-sm font-bold text-ink truncate">
                          {product?.name || sub.productCode}
                        </p>
                        <p className="font-mono text-[11px] text-ink-muted">
                          {sub.activePackage !== 'NONE'
                            ? `${sub.activePackage} Package`
                            : 'Individual Items'}
                        </p>
                      </div>
                    </div>
                    <Badge tone={sub.status === 'ACTIVE' ? 'success' : 'neutral'}>
                      {sub.status}
                    </Badge>
                  </div>

                  <p className="text-xs text-ink-muted">
                    Purchased items: {sub.purchasedItemIds?.length || 0}
                    {sub.packageEndDate ? ` · Valid until ${sub.packageEndDate.slice(0, 10)}` : ''}
                  </p>
                </div>

                <div className="border-t border-outline-variant/40 pt-3 flex items-center justify-between gap-2">
                  <Badge tone="brand">{sub.activePackage}</Badge>
                  {onCancelPackage && sub.status === 'ACTIVE' && sub.activePackage !== 'NONE' && (
                    <Button
                      type="button"
                      variant="outline"
                      className="px-2.5 py-1 text-xs text-danger"
                      onClick={() => onCancelPackage(sub.productCode)}
                    >
                      Cancel Package
                    </Button>
                  )}
                </div>
              </Card>
            )
          })}
        </div>
      )}
    </section>
  )
}
