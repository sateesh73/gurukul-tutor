import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '../../shared/api/apiClient'
import { Badge } from '../../shared/components/Badge'
import { Button } from '../../shared/components/Button'
import { Card } from '../../shared/components/Card'
import { Input, Select } from '../../shared/components/Input'
import { EnrolledServicesSection } from '../subscription/EnrolledServicesSection'
import { subscriptionApi } from '../subscription/subscriptionApi'
import type {
  CompanySubscriptionDto,
  ProductDto,
  StudentSubscriptionDto,
} from '../subscription/types'
import { AuditTrailCard } from './AuditTrailCard'
import { authApi } from './authApi'
import { useAuth } from './AuthContext'
import type { AccessRole, CompanyDto, UserDto } from './types'

export function CompanyAdminDashboardPage() {
  const { user } = useAuth()
  const [company, setCompany] = useState<CompanyDto | null>(null)
  const [members, setMembers] = useState<UserDto[]>([])
  const [products, setProducts] = useState<ProductDto[]>([])
  const [companySubs, setCompanySubs] = useState<CompanySubscriptionDto[]>([])
  const [studentSubs, setStudentSubs] = useState<StudentSubscriptionDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [editingUserId, setEditingUserId] = useState<number | null>(null)
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [access, setAccess] = useState<AccessRole>('TEACHER')
  const [saving, setSaving] = useState(false)

  const [editingCompanyName, setEditingCompanyName] = useState('')
  const [editingCompany, setEditingCompany] = useState(false)
  const [savingCompany, setSavingCompany] = useState(false)

  const companyId = user?.companyId
  const canAdministerCompany = Boolean(user?.isCompanyAdmin || user?.isGurukulAdmin)

  const loadData = useCallback(async () => {
    if (!companyId) return
    setLoading(true)
    setError(null)
    try {
      const [companies, companyUsers, prodList, myCompanySubs, myStudentSubs] = await Promise.all([
        authApi.getCompanies(),
        authApi.getUsersByCompany(companyId),
        subscriptionApi.getProducts().catch(() => []),
        subscriptionApi.getMyCompanySubscriptions().catch(() => []),
        subscriptionApi.getMyStudentSubscriptions().catch(() => []),
      ])
      const found = companies.find((c) => c.companyId === companyId) || companies[0] || null
      setCompany(found)
      setEditingCompanyName(found?.name || '')
      setMembers(companyUsers)
      setProducts(prodList)
      setCompanySubs(myCompanySubs)
      setStudentSubs(myStudentSubs)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load company dashboard')
    } finally {
      setLoading(false)
    }
  }, [companyId])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const resetForm = () => {
    setEditingUserId(null)
    setUsername('')
    setEmail('')
    setPassword('')
    setAccess('TEACHER')
  }

  const handleSaveUser = async (e: FormEvent) => {
    e.preventDefault()
    if (!companyId) return
    setError(null)
    setSaving(true)
    try {
      if (editingUserId !== null) {
        await authApi.updateUser(editingUserId, {
          username: username.trim(),
          email: email.trim(),
          ...(password.trim() ? { password } : {}),
          companyId,
          access,
        })
      } else {
        await authApi.createUser({
          username: username.trim(),
          email: email.trim(),
          password,
          companyId,
          access,
        })
      }
      resetForm()
      await loadData()
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : editingUserId !== null
            ? 'Failed to update member'
            : 'Failed to invite user',
      )
    } finally {
      setSaving(false)
    }
  }

  const handleEditMember = (member: UserDto) => {
    setEditingUserId(member.userId)
    setUsername(member.username)
    setEmail(member.email)
    setPassword('')
    setAccess(member.access)
  }

  const handleDeleteMember = async (userId: number) => {
    setError(null)
    try {
      await authApi.deleteUser(userId)
      if (editingUserId === userId) {
        resetForm()
      }
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to remove member')
    }
  }

  const handleSaveCompany = async (e: FormEvent) => {
    e.preventDefault()
    if (!company) return
    setError(null)
    setSavingCompany(true)
    try {
      const updated = await authApi.updateCompany(company.companyId, {
        name: editingCompanyName.trim(),
        code: company.code,
      })
      setCompany(updated)
      setEditingCompany(false)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to update company')
    } finally {
      setSavingCompany(false)
    }
  }

  const facultyCount = members.filter((m) => m.access === 'TEACHER' || m.access === 'ASSOCIATE').length
  const studentCount = members.filter((m) => m.access === 'STUDENT').length

  return (
    <div className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <Badge tone="tertiary">
            Company Admin · {company ? `${company.name} (${company.code})` : `Company #${companyId}`}
          </Badge>
          <h1 className="mt-2 font-display text-3xl font-bold text-ink">
            Institution Dashboard
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            Manage faculty, associates, and students strictly within your institution boundary.
          </p>
        </div>
        <div className="flex items-center gap-2">
          {canAdministerCompany && company && (
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setEditingCompanyName(company.name)
                setEditingCompany((prev) => !prev)
              }}
            >
              {editingCompany ? 'Close Edit' : 'Edit Institution'}
            </Button>
          )}
          <Button variant="outline" onClick={loadData} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </Button>
        </div>
      </div>

      {editingCompany && company && (
        <Card>
          <form onSubmit={handleSaveCompany} className="flex flex-wrap items-end gap-4">
            <Input
              label="Institution Name"
              value={editingCompanyName}
              onChange={(e) => setEditingCompanyName(e.target.value)}
              required
              className="flex-1 min-w-[220px]"
            />
            <Button type="submit" disabled={savingCompany}>
              {savingCompany ? 'Saving...' : 'Save Institution'}
            </Button>
          </form>
        </Card>
      )}

      {error && (
        <div className="rounded-lg bg-danger-container px-4 py-3 text-xs font-medium text-on-danger-container">
          {error}
        </div>
      )}

      {/* KPI Row */}
      <div className="grid gap-6 sm:grid-cols-3">
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Total Members</p>
          <p className="mt-2 font-display text-3xl font-bold tabular-nums text-ink">
            {members.length}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Faculty &amp; Associates</p>
          <p className="mt-2 font-display text-3xl font-bold tabular-nums text-ink">
            {facultyCount}
          </p>
        </Card>
        <Card tone="low">
          <p className="text-xs font-semibold text-ink-muted">Enrolled Students</p>
          <p className="mt-2 font-display text-3xl font-bold tabular-nums text-ink">
            {studentCount}
          </p>
        </Card>
      </div>

      {/* Enrolled Services Cards */}
      <EnrolledServicesSection
        products={products}
        companySubs={companySubs}
        studentSubs={studentSubs}
        loading={loading}
        title="Enrolled Institution Services"
        subtitle="Services and packages active for this institution."
      />

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Company Members Table */}
        <Card className="lg:col-span-2 overflow-hidden p-0">
          <div className="px-6 py-4 border-b border-outline-variant/60 flex items-center justify-between">
            <h2 className="font-display text-lg font-semibold text-ink">Institution Members</h2>
            <span className="font-mono text-xs text-ink-muted">company_id: {companyId}</span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-surface-low text-xs font-semibold text-ink-muted">
                <tr>
                  <th className="px-6 py-3">Username</th>
                  <th className="px-6 py-3">Email</th>
                  <th className="px-6 py-3">Role</th>
                  <th className="px-6 py-3">Status</th>
                  <th className="px-6 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-outline-variant/40">
                {members.map((m) => (
                  <tr key={m.userId} className="hover:bg-surface-low/50 transition-colors">
                    <td className="px-6 py-3.5 font-medium text-ink">{m.username}</td>
                    <td className="px-6 py-3.5 text-ink-muted">{m.email}</td>
                    <td className="px-6 py-3.5">
                      <Badge tone={m.access === 'ADMIN' ? 'brand' : 'neutral'}>{m.access}</Badge>
                    </td>
                    <td className="px-6 py-3.5">
                      <Badge tone={m.enabled ? 'success' : 'warning'}>
                        {m.enabled ? 'Active' : 'Disabled'}
                      </Badge>
                    </td>
                    <td className="px-6 py-3.5 text-right space-x-2">
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs"
                        onClick={() => handleEditMember(m)}
                      >
                        Edit
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        className="px-2.5 py-1 text-xs text-danger"
                        onClick={() => handleDeleteMember(m.userId)}
                      >
                        Remove
                      </Button>
                    </td>
                  </tr>
                ))}
                {!loading && members.length === 0 && (
                  <tr>
                    <td colSpan={5} className="px-6 py-8 text-center text-ink-muted">
                      No members found in your company.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </Card>

        {/* Invite / Edit Member Form */}
        <Card>
          <h2 className="font-display text-lg font-semibold text-ink">
            {editingUserId !== null ? `Edit Member #${editingUserId}` : 'Invite Member'}
          </h2>
          <p className="mt-1 text-xs text-ink-muted">
            Accounts are bound to <span className="font-mono">company_id: {companyId}</span>.
          </p>
          <form onSubmit={handleSaveUser} className="mt-5 space-y-4">
            <Input
              label="Username"
              placeholder="e.g. ananya.teacher"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
            />
            <Input
              label="Email"
              type="email"
              placeholder="ananya@school.edu"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
            <Input
              label={editingUserId !== null ? 'New Password (optional)' : 'Temporary Password'}
              type="password"
              placeholder={editingUserId !== null ? 'Leave blank to keep current password' : '••••••••'}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required={editingUserId === null}
            />
            <Select
              label="Access Role"
              value={access}
              onChange={(e) => setAccess(e.target.value as AccessRole)}
            >
              {canAdministerCompany && <option value="ADMIN">Admin (Level 1)</option>}
              <option value="ASSOCIATE">Associate (Level 2)</option>
              <option value="TEACHER">Teacher (Level 3)</option>
              <option value="STUDENT">Student (Level 4)</option>
              <option value="TEMP">Temp (Level 5)</option>
            </Select>
            <div className="flex gap-2">
              <Button type="submit" className="flex-1" disabled={saving}>
                {saving
                  ? 'Saving...'
                  : editingUserId !== null
                    ? 'Update Member'
                    : 'Invite User'}
              </Button>
              {editingUserId !== null && (
                <Button type="button" variant="outline" onClick={resetForm}>
                  Cancel
                </Button>
              )}
            </div>
          </form>
        </Card>
      </div>

      {canAdministerCompany && <AuditTrailCard />}
    </div>
  )
}
