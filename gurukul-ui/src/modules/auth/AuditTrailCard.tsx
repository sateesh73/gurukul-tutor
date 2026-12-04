import { useEffect, useState } from 'react'
import { Badge } from '../../shared/components/Badge'
import { Card } from '../../shared/components/Card'
import { authApi } from './authApi'
import type { AuditLogDto } from './types'

export function AuditTrailCard({ refreshKey = 0 }: { refreshKey?: number }) {
  const [logs, setLogs] = useState<AuditLogDto[]>([])
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    authApi
      .getAuditLogs(15)
      .then((list) => {
        if (!cancelled) setLogs(list)
      })
      .catch(() => {
        if (!cancelled) setLogs([])
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [refreshKey])

  return (
    <Card className="overflow-hidden p-0">
      <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
        <div>
          <h2 className="font-display text-lg font-semibold text-ink">Audit Trail</h2>
          <p className="text-xs text-ink-muted">
            Traceable security, tenant, and user events with correlation IDs.
          </p>
        </div>
        <span className="font-mono text-xs text-ink-muted">
          {loading ? 'Loading...' : `${logs.length} recent`}
        </span>
      </div>
      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead className="bg-surface-low text-ink-muted font-semibold">
            <tr>
              <th className="px-5 py-3">Action</th>
              <th className="px-5 py-3">Actor</th>
              <th className="px-5 py-3">Details</th>
              <th className="px-5 py-3">Correlation ID</th>
              <th className="px-5 py-3 text-right">Time</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-outline-variant/40">
            {logs.map((entry) => (
              <tr key={entry.id} className="hover:bg-surface-low/50 transition-colors">
                <td className="px-5 py-3">
                  <Badge tone="neutral">{entry.action}</Badge>
                </td>
                <td className="px-5 py-3 font-medium text-ink">{entry.actorUsername}</td>
                <td className="px-5 py-3 text-ink-muted max-w-xs truncate">
                  {entry.details || entry.target || '—'}
                </td>
                <td className="px-5 py-3 font-mono text-[11px] text-ink-muted">
                  {entry.correlationId || 'none'}
                </td>
                <td className="px-5 py-3 text-right font-mono text-[11px] text-ink-muted">
                  {entry.createdAt?.slice(0, 19).replace('T', ' ')}
                </td>
              </tr>
            ))}
            {!loading && logs.length === 0 && (
              <tr>
                <td colSpan={5} className="px-5 py-6 text-center text-ink-muted">
                  No audit events recorded yet.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </Card>
  )
}
