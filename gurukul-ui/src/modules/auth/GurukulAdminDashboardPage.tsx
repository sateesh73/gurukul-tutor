import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input } from '../../shared/components/Input'
import { AuditTrailCard } from './AuditTrailCard'
import { authApi } from './authApi'
import type { CompanyDto, OnboardingRequestDto, UserDto } from './types'

export function GurukulAdminDashboardPage() {
  const [companies, setCompanies] = useState<CompanyDto[]>([])
  const [users, setUsers] = useState<UserDto[]>([])
  const [onboardingRequests, setOnboardingRequests] = useState<OnboardingRequestDto[]>([])
  const [loading, setLoading] = useState(true)
  const [editingCompanyId, setEditingCompanyId] = useState<number | null>(null)
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [compList, userList, reqList] = await Promise.all([
        authApi.getCompanies(),
        authApi.getUsers(),
        authApi.getOnboardingRequests().catch(() => []),
      ])
      setCompanies(compList)
      setUsers(userList)
      setOnboardingRequests(reqList)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load platform data')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const resetForm = () => {
    setEditingCompanyId(null)
    setName('')
    setCode('')
  }

  const handleSaveCompany = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSaving(true)
    try {
      const payload = { name: name.trim(), code: code.trim().toUpperCase() }
      if (editingCompanyId !== null) {
        await authApi.updateCompany(editingCompanyId, payload)
      } else {
        await authApi.createCompany(payload)
      }
      resetForm()
      await loadData()
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : editingCompanyId !== null
            ? 'Failed to update company'
            : 'Failed to register company',
      )
    } finally {
      setSaving(false)
    }
  }

  const handleEditCompany = (company: CompanyDto) => {
    setEditingCompanyId(company.companyId)
    setName(company.name)
    setCode(company.code)
  }

  const handleDeleteCompany = async (companyId: number) => {
    setError(null)
    try {
      await authApi.deleteCompany(companyId)
      if (editingCompanyId === companyId) {
        resetForm()
      }
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete company')
    }
  }

  const handleApproveOnboarding = async (id: number) => {
    setError(null)
    try {
      await authApi.approveOnboardingRequest(id)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to approve onboarding request')
    }
  }

  const handleRejectOnboarding = async (id: number) => {
    setError(null)
    try {
      await authApi.rejectOnboardingRequest(id)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to reject onboarding request')
    }
  }

  const handleDeleteUser = async (userId: number) => {
    setError(null)
    try {
      await authApi.deleteUser(userId)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete user')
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
          <p className="text-xs font-semibold text-ink-muted">Platform Status</p>
          <p className="mt-2 text-sm font-semibold text-success">
            All systems operational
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
                  <th className="px-6 py-3 text-right">Actions</th>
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
                    <td className="px-6 py-3.5 text-right space-x-2">
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs"
                        onClick={() => handleEditCompany(c)}
                      >
                        Edit
                      </Button>
                      {c.companyId !== 1 && (
                        <Button
                          type="button"
                          variant="ghost"
                          className="px-2.5 py-1 text-xs text-danger"
                          onClick={() => handleDeleteCompany(c.companyId)}
                        >
                          Delete
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
                {!loading && companies.length === 0 && (
                  <tr>
                    <td colSpan={4} className="px-6 py-8 text-center text-ink-muted">
                      No companies registered yet.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </Card>

        {/* Register / Edit Company Form */}
        <Card>
          <h2 className="font-display text-lg font-semibold text-ink">
            {editingCompanyId !== null ? `Edit Company #${editingCompanyId}` : 'Register Company'}
          </h2>
          <p className="mt-1 text-xs text-ink-muted">
            {editingCompanyId !== null
              ? 'Update institution name or code.'
              : 'Auto-provisions an initial Company Admin user for the institution.'}
          </p>
          <form onSubmit={handleSaveCompany} className="mt-5 space-y-4">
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
            <div className="flex gap-2">
              <Button type="submit" className="flex-1" disabled={saving}>
                {saving
                  ? 'Saving...'
                  : editingCompanyId !== null
                    ? 'Update Company'
                    : 'Register Company'}
              </Button>
              {editingCompanyId !== null && (
                <Button type="button" variant="outline" onClick={resetForm}>
                  Cancel
                </Button>
              )}
            </div>
          </form>
        </Card>
      </div>

      {/* Onboarding Requests Queue */}
      {onboardingRequests.length > 0 && (
        <Card className="overflow-hidden p-0">
          <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
            <div>
              <h2 className="font-display text-lg font-semibold text-ink">Onboarding Requests</h2>
              <p className="text-xs text-ink-muted">
                Approve to auto-provision the institution and its Company Admin account.
              </p>
            </div>
            <span className="font-mono text-xs text-ink-muted">
              {onboardingRequests.filter((r) => r.status === 'PENDING').length} pending
            </span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
                <tr>
                  <th className="px-6 py-3">Institution</th>
                  <th className="px-6 py-3">Contact Email</th>
                  <th className="px-6 py-3">Status</th>
                  <th className="px-6 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/40">
                {onboardingRequests.map((req) => (
                  <tr key={req.id} className="hover:bg-surface-low/50 transition-colors">
                    <td className="px-6 py-3.5 font-medium text-ink">{req.institutionName}</td>
                    <td className="px-6 py-3.5 text-ink-muted">{req.contactEmail}</td>
                    <td className="px-6 py-3.5">
                      <Badge
                        tone={
                          req.status === 'APPROVED'
                            ? 'success'
                            : req.status === 'REJECTED'
                              ? 'error'
                              : 'warning'
                        }
                      >
                        {req.status}
                      </Badge>
                    </td>
                    <td className="px-6 py-3.5 text-right space-x-2">
                      {req.status === 'PENDING' ? (
                        <>
                          <Button
                            type="button"
                            className="px-2.5 py-1 text-xs"
                            onClick={() => handleApproveOnboarding(req.id)}
                          >
                            Approve &amp; Provision
                          </Button>
                          <Button
                            type="button"
                            variant="ghost"
                            className="px-2.5 py-1 text-xs text-danger"
                            onClick={() => handleRejectOnboarding(req.id)}
                          >
                            Reject
                          </Button>
                        </>
                      ) : (
                        <span className="font-mono text-xs text-ink-muted">
                          {req.provisionedCompanyCode ?? req.reviewedBy ?? 'Reviewed'}
                        </span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {/* Platform Users Table */}
      <Card className="overflow-hidden p-0">
        <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
          <h2 className="font-display text-lg font-semibold text-ink">Platform Users</h2>
          <span className="font-mono text-xs text-ink-muted">{users.length} total</span>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
              <tr>
                <th className="px-6 py-3">Username</th>
                <th className="px-6 py-3">Email</th>
                <th className="px-6 py-3">Company</th>
                <th className="px-6 py-3">Role</th>
                <th className="px-6 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-outline-variant/40">
              {users.map((u) => (
                <tr key={u.userId} className="hover:bg-surface-low/50 transition-colors">
                  <td className="px-6 py-3.5 font-medium text-ink">{u.username}</td>
                  <td className="px-6 py-3.5 text-ink-muted">{u.email}</td>
                  <td className="px-6 py-3.5 font-mono text-xs">#{u.companyId}</td>
                  <td className="px-6 py-3.5">
                    <Badge tone={u.access === 'ADMIN' ? 'brand' : 'neutral'}>{u.access}</Badge>
                  </td>
                  <td className="px-6 py-3.5 text-right">
                    <Button
                      type="button"
                      variant="ghost"
                      className="px-2.5 py-1 text-xs text-danger"
                      onClick={() => handleDeleteUser(u.userId)}
                    >
                      Delete
                    </Button>
                  </td>
                </tr>
              ))}
              {!loading && users.length === 0 && (
                <tr>
                  <td colSpan={5} className="px-6 py-8 text-center text-ink-muted">
                    No platform users found.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </Card>

      <AuditTrailCard />
    </div>
  )
}
