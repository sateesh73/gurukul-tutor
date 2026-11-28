import { useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { authApi } from './authApi'
import type { CompanyDto, UserDto } from './types'

export function GurukulAdminDashboardPage() {
  const [companies, setCompanies] = useState<CompanyDto[]>([])
  const [users, setUsers] = useState<UserDto[]>([])
  const [loading, setLoading] = useState(true)
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [creating, setCreating] = useState(false)

  const loadData = async () => {
    setLoading(true)
    setError(null)
    try {
      const [compList, userList] = await Promise.all([
        authApi.getCompanies(),
        authApi.getUsers(),
      ])
      setCompanies(compList)
      setUsers(userList)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load platform data')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadData()
  }, [])

  const handleCreateCompany = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setCreating(true)
    try {
      await authApi.createCompany({ name: name.trim(), code: code.trim().toUpperCase() })
      setName('')
      setCode('')
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to register company')
    } finally {
      setCreating(false)
    }
  }

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="brand">Gurukul Superadmin · Global Platform</Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">
            Platform Overview Dashboard
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Manage partner schools, colleges, coaching centers, and platform-wide users.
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

      {/* KPI Row */}
      <div className="grid gap-6 sm:grid-cols-3">
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Partner Companies</p>
          <p className="mt-2 font-display text-3xl font-bold tabular-nums text-ink">
            {companies.length}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Total Platform Users</p>
          <p className="mt-2 font-display text-3xl font-bold tabular-nums text-ink">
            {users.length}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Core Services</p>
          <p className="mt-2 font-mono text-sm font-semibold text-success">
            auth:8040 · course:8041 · sub:8042
          </p>
        </Card>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Companies Table */}
        <Card className="lg:col-span-2 overflow-hidden p-0">
          <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
            <h2 className="font-display text-lg font-semibold text-ink">Registered Companies</h2>
            <span className="font-mono text-xs text-ink-muted">{companies.length} total</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
                <tr>
                  <th className="px-6 py-3">ID</th>
                  <th className="px-6 py-3">Institution Name</th>
                  <th className="px-6 py-3">Code</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/40">
                {companies.map((c) => (
                  <tr key={c.companyId} className="hover:bg-surface-low/50 transition-colors">
                    <td className="px-6 py-3.5 font-mono text-xs tabular-nums">{c.companyId}</td>
                    <td className="px-6 py-3.5 font-medium text-ink">{c.name}</td>
                    <td className="px-6 py-3.5">
                      <Badge tone={c.companyId === 1 ? 'brand' : 'neutral'}>{c.code}</Badge>
                    </td>
                  </tr>
                ))}
                {!loading && companies.length === 0 && (
                  <tr>
                    <td colSpan={3} className="px-6 py-8 text-center text-ink-muted">
                      No companies registered yet.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </Card>

        {/* Register Company Form */}
        <Card>
          <h2 className="font-display text-lg font-semibold text-ink">Register Company</h2>
          <p className="mt-1 text-xs text-ink-muted">
            Auto-provisions an initial Company Admin user via <span className="font-mono">CompanyCreatedEvent</span>.
          </p>
          <form onSubmit={handleCreateCompany} className="mt-5 space-y-4">
            <Input
              label="Institution Name"
              placeholder="e.g. Stanford Coaching"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
            <Input
              label="Company Code"
              placeholder="e.g. STANFORD"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              required
            />
            <Button type="submit" className="w-full" disabled={creating}>
              {creating ? 'Registering...' : 'Register Company'}
            </Button>
          </form>
        </Card>
      </div>
    </div>
  )
}
