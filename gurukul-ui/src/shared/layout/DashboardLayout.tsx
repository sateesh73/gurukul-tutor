import { useEffect, useMemo, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router'
import { Badge } from '../components/Badge'
import { Button } from '../components/Button'
import { SearchableDropdown, type DropdownOption } from '../components/SearchableDropdown'
import { ThemeToggle } from '../components/ThemeToggle'
import { authApi } from '../../modules/auth/authApi'
import { useAuth } from '../../modules/auth/AuthContext'
import { ACCESS_LEVEL_MAP, type AccessRole, type CompanyDto } from '../../modules/auth/types'

const ALL_ACCESS_ROLES: AccessRole[] = ['ADMIN', 'ASSOCIATE', 'TEACHER', 'STUDENT', 'TEMP']

const ACCESS_LABELS: Record<AccessRole, { label: string; sublabel: string }> = {
  ADMIN: { label: 'Admin', sublabel: 'L1 · Full institution access' },
  ASSOCIATE: { label: 'Associate', sublabel: 'L2 · Operations & support' },
  TEACHER: { label: 'Teacher', sublabel: 'L3 · Courses & quizzes' },
  STUDENT: { label: 'Student', sublabel: 'L4 · Learning & exams' },
  TEMP: { label: 'Temp', sublabel: 'L5 · Limited preview' },
}

interface NavItem {
  to: string
  label: string
  visible: boolean
}

export function DashboardLayout() {
  const { user, logout, switchCompany, switchAccess } = useAuth()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [companies, setCompanies] = useState<CompanyDto[]>([])
  const [switching, setSwitching] = useState(false)

  useEffect(() => {
    if (!user?.canSwitchContext) {
      setCompanies([])
      return
    }
    authApi
      .getCompaniesForSwitcher()
      .then(setCompanies)
      .catch(() => setCompanies([]))
  }, [user?.canSwitchContext])

  const companyOptions: DropdownOption[] = useMemo(
    () =>
      companies.map((c) => ({
        value: String(c.companyId),
        label: c.name,
        sublabel: c.code,
        badge: c.companyId === user?.homeCompanyId ? 'Home' : undefined,
      })),
    [companies, user?.homeCompanyId],
  )

  const accessOptions: DropdownOption[] = useMemo(() => {
    const homeAccess = user?.homeAccess ?? user?.access ?? 'ADMIN'
    const minLevel = ACCESS_LEVEL_MAP[homeAccess]
    return ALL_ACCESS_ROLES.filter((role) => ACCESS_LEVEL_MAP[role] >= minLevel).map((role) => ({
      value: role,
      label: ACCESS_LABELS[role].label,
      sublabel: ACCESS_LABELS[role].sublabel,
      badge: role === homeAccess ? 'Home' : undefined,
    }))
  }, [user?.homeAccess, user?.access])

  const activeCompanyName = useMemo(() => {
    if (!user?.companyId) return 'No institution'
    const match = companies.find((c) => c.companyId === user.companyId)
    return match ? match.name : `Institution #${user.companyId}`
  }, [companies, user?.companyId])

  const handleContextChange = async (value: string) => {
    const targetId = Number(value)
    if (!Number.isFinite(targetId)) return
    setSwitching(true)
    try {
      await switchCompany(targetId === user?.homeCompanyId ? null : targetId)
      const effectiveAccess = user?.access ?? 'ADMIN'
      if (ACCESS_LEVEL_MAP[effectiveAccess] >= 3) {
        navigate('/courses')
      } else if (targetId !== user?.homeCompanyId) {
        navigate('/company/dashboard')
      } else if (effectiveAccess === 'ADMIN') {
        navigate('/admin/dashboard')
      }
    } finally {
      setSwitching(false)
    }
  }

  const handleAccessChange = async (value: string) => {
    const targetAccess = value as AccessRole
    if (!(targetAccess in ACCESS_LEVEL_MAP)) return
    const homeAccess = user?.homeAccess ?? user?.access ?? 'ADMIN'
    setSwitching(true)
    try {
      await switchAccess(targetAccess === homeAccess ? null : targetAccess)
      if (ACCESS_LEVEL_MAP[targetAccess] >= 3) {
        navigate('/courses')
      } else if (user?.companyId && user.companyId !== user.homeCompanyId) {
        navigate('/company/dashboard')
      } else if (targetAccess === 'ADMIN') {
        navigate('/admin/dashboard')
      } else {
        navigate('/company/dashboard')
      }
    } finally {
      setSwitching(false)
    }
  }

  const navItems: NavItem[] = [
    {
      to: '/admin/dashboard',
      label: 'Gurukul Admin',
      visible: Boolean(user?.isGurukulAdmin),
    },
    {
      to: '/company/dashboard',
      label: 'Company Admin',
      visible: Boolean(
        user?.isCompanyAdmin ||
          user?.isGurukulAdmin ||
          (user?.canSwitchContext && user.accessLevel <= 2 && user?.isContextSwitched),
      ),
    },
    {
      to: '/courses',
      label: 'Courses & Lessons',
      visible: true,
    },
    {
      to: '/quizzes',
      label: 'Quizzes & Exams',
      visible: true,
    },
    {
      to: '/subscriptions',
      label: 'Products & Plans',
      visible: true,
    },
  ].filter((item) => item.visible)

  const navClass = ({ isActive }: { isActive: boolean }) =>
    `flex items-center justify-between rounded-lg px-3.5 py-2.5 text-sm font-semibold transition-colors duration-120 ${
      isActive
        ? 'bg-brand-container text-white'
        : 'text-ink-muted hover:text-ink hover:bg-surface-container'
    }`

  const sidebarContent = (
    <div className="flex h-full flex-col p-4 space-y-6">
      <div className="flex items-center gap-3 px-2 pt-1">
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-brand-container text-white font-display font-bold text-lg shadow-sm">
          G
        </div>
        <div className="min-w-0">
          <p className="font-display text-sm font-bold text-ink leading-tight truncate">Gurukul Tutor</p>
          <p className="font-mono text-[11px] text-ink-muted truncate">Clarity Academic</p>
        </div>
      </div>

      <nav className="space-y-1">
        {navItems.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            onClick={() => setMobileOpen(false)}
            className={navClass}
          >
            <span>{item.label}</span>
          </NavLink>
        ))}
      </nav>

      {user && (
        <div className="border-t border-outline-variant/50 pt-4 px-1 space-y-1.5">
          <p className="text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
            Active Institution
          </p>
          <p className="truncate text-xs font-semibold text-ink">{activeCompanyName}</p>
          {user.isContextSwitched && (
            <Badge tone="warning" className="whitespace-nowrap">
              Context Switched
            </Badge>
          )}
        </div>
      )}
    </div>
  )

  return (
    <div className="min-h-screen flex bg-canvas text-ink">
      {/* Desktop persistent 240px left rail */}
      <aside className="hidden lg:block w-60 shrink-0 border-r border-outline-variant/60 bg-surface-lowest">
        {sidebarContent}
      </aside>

      {/* Mobile slide-over drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div
            className="fixed inset-0 bg-black/40"
            onClick={() => setMobileOpen(false)}
          />
          <aside className="relative z-50 w-64 bg-surface-lowest border-r border-outline-variant/60">
            {sidebarContent}
          </aside>
        </div>
      )}

      {/* Main workspace */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-30 min-h-16 border-b border-outline-variant/60 bg-surface-lowest/90 backdrop-blur px-4 sm:px-6 py-2 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden rounded-lg border border-outline-variant px-2.5 py-1.5 text-xs font-semibold text-ink"
            >
              Menu
            </button>
            <span className="text-xs font-medium text-ink-muted hidden sm:inline">
              Gurukul Learning Workspace
            </span>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            {user?.canSwitchContext && (
              <div className="flex items-center gap-2">
                {companyOptions.length > 0 && (
                  <SearchableDropdown
                    label="Company"
                    ariaLabel="Switch Company Context"
                    options={companyOptions}
                    value={String(user.companyId ?? user.homeCompanyId ?? 1)}
                    onChange={(val) => void handleContextChange(val)}
                    searchPlaceholder="Search company..."
                    disabled={switching}
                    minWidthClass="min-w-[170px]"
                  />
                )}
                <SearchableDropdown
                  label="Access"
                  ariaLabel="Switch Access Level"
                  options={accessOptions}
                  value={user.access}
                  onChange={(val) => void handleAccessChange(val)}
                  searchPlaceholder="Search access..."
                  disabled={switching}
                  minWidthClass="min-w-[130px]"
                />
              </div>
            )}
            <ThemeToggle />
            {user && (
              <div className="flex items-center gap-2 border-l border-outline-variant/60 pl-2.5">
                <div className="hidden md:flex items-center gap-2 rounded-lg border border-outline-variant/60 bg-surface-low px-2.5 py-1">
                  <span className="max-w-[120px] truncate text-xs font-semibold text-ink">
                    {user.username}
                  </span>
                  <Badge
                    tone={user.isGurukulAdmin ? 'brand' : 'tertiary'}
                    className="whitespace-nowrap shrink-0"
                  >
                    {user.isGurukulAdmin ? 'GURUKUL ADMIN' : user.access}
                  </Badge>
                </div>
                <Button
                  variant="outline"
                  className="px-3 py-1.5 text-xs whitespace-nowrap"
                  onClick={logout}
                >
                  Sign Out
                </Button>
              </div>
            )}
          </div>
        </header>

        <main className="flex-1 max-w-[1440px] w-full mx-auto p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
