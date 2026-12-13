import { useEffect, useMemo, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { Badge } from '../components/Badge'
import { Button } from '../components/Button'
import { SearchableDropdown, type DropdownOption } from '../components/SearchableDropdown'
import { NotificationBell } from '../../modules/notifications/NotificationBell'
import { CommandPalette } from '../components/CommandPalette'
import { GuidedTour } from '../components/GuidedTour'
import { PomodoroTimer } from '../components/PomodoroTimer'
import { ThemeToggle } from '../components/ThemeToggle'
import { authApi } from '../../modules/auth/authApi'
import { useAuth } from '../../modules/auth/AuthContext'
import { ACCESS_LEVEL_MAP, type AccessRole, type CompanyDto } from '../../modules/auth/types'

const SWITCHABLE_ACCESS_ROLES: AccessRole[] = ['ADMIN', 'ASSOCIATE', 'TEACHER', 'STUDENT']

const ACCESS_LABELS: Record<Exclude<AccessRole, 'TEMP'>, { label: string; sublabel: string }> = {
  ADMIN: { label: 'Admin', sublabel: 'L1 · Full institution access' },
  ASSOCIATE: { label: 'Associate', sublabel: 'L2 · Operations & support' },
  TEACHER: { label: 'Teacher', sublabel: 'L3 · Courses & quizzes' },
  STUDENT: { label: 'Student', sublabel: 'L4 · Learning & exams' },
}

interface NavItem {
  to: string
  label: string
  visible: boolean
}

export function DashboardLayout() {
  const { user, logout, switchCompany, switchAccess } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [mobileAccessOpen, setMobileAccessOpen] = useState(false)
  const [companies, setCompanies] = useState<CompanyDto[]>([])
  const [switching, setSwitching] = useState(false)
  const [accessMenuOpen, setAccessMenuOpen] = useState(false)
  const accessMenuRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!accessMenuOpen) return
    const handlePointerDown = (e: MouseEvent) => {
      if (accessMenuRef.current && !accessMenuRef.current.contains(e.target as Node)) {
        setAccessMenuOpen(false)
      }
    }
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setAccessMenuOpen(false)
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [accessMenuOpen])

  useEffect(() => {
    if (!mobileOpen) {
      setMobileAccessOpen(false)
      return
    }
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMobileOpen(false)
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => document.removeEventListener('keydown', handleKeyDown)
  }, [mobileOpen])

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

  const companyOptions: DropdownOption[] = useMemo(() => {
    if (companies.length > 0) {
      return companies.map((c) => ({
        value: String(c.companyId),
        label: c.name,
        sublabel: c.code,
        badge: c.companyId === user?.homeCompanyId ? 'Home' : undefined,
      }))
    }
    const fallbackId = user?.companyId ?? user?.homeCompanyId ?? 1
    return [
      {
        value: String(fallbackId),
        label: fallbackId === 1 ? 'Gurukul' : `Institution #${fallbackId}`,
        badge: fallbackId === user?.homeCompanyId ? 'Home' : undefined,
      },
    ]
  }, [companies, user?.companyId, user?.homeCompanyId])

  const accessOptions = useMemo(() => {
    const homeAccess = user?.homeAccess ?? user?.access ?? 'ADMIN'
    const minLevel = ACCESS_LEVEL_MAP[homeAccess]
    return SWITCHABLE_ACCESS_ROLES.filter((role) => ACCESS_LEVEL_MAP[role] >= minLevel).map(
      (role) => {
        const meta = ACCESS_LABELS[role as Exclude<AccessRole, 'TEMP'>]
        return {
          value: role,
          label: meta.label,
          sublabel: meta.sublabel,
          badge: role === homeAccess ? 'Home' : undefined,
        }
      },
    )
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

  const navItems: NavItem[] = useMemo(
    () =>
      [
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
          to: '/notes',
          label: 'Notes & Tools',
          visible: true,
        },
        {
          to: '/attendance',
          label: 'Attendance & Calendar',
          visible: true,
        },
        {
          to: '/chat',
          label: 'Chat & Study Rooms',
          visible: true,
        },
        {
          to: '/studio',
          label: 'Classroom Studio',
          visible: true,
        },
        {
          to: '/subscriptions',
          label: 'Products & Plans',
          visible: true,
        },
      ].filter((item) => item.visible),
    [user?.isGurukulAdmin, user?.isCompanyAdmin, user?.canSwitchContext, user?.accessLevel, user?.isContextSwitched],
  )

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

      {/* Mobile slide-over drawer (right side, includes all top-bar tools & inline dropdowns) */}
      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex justify-end lg:hidden">
          <div
            className="fixed inset-0 bg-black/40 backdrop-blur-[1px] animate-fade-in"
            onClick={() => setMobileOpen(false)}
          />
          <aside
            aria-label="Mobile Navigation"
            className="relative z-50 flex h-full w-80 max-w-[88vw] flex-col bg-surface-lowest border-l border-outline-variant/60 shadow-2xl overflow-y-auto p-4 space-y-5 animate-slide-in-right"
          >
            {/* Drawer Header */}
            <div className="flex items-center justify-between gap-2 border-b border-outline-variant/50 pb-3">
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand-container text-white font-display font-bold text-base shadow-sm">
                  G
                </div>
                <div className="min-w-0">
                  <p className="font-display text-sm font-bold text-ink leading-tight truncate">
                    Gurukul Tutor
                  </p>
                  <p className="font-mono text-[10px] text-ink-muted truncate">Clarity Academic</p>
                </div>
              </div>
              <button
                type="button"
                aria-label="Close navigation menu"
                onClick={() => setMobileOpen(false)}
                className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-outline-variant/70 bg-surface-low text-ink hover:bg-surface-container cursor-pointer"
              >
                <svg viewBox="0 0 20 20" fill="currentColor" className="h-4 w-4" aria-hidden="true">
                  <path d="M6.28 5.22a.75.75 0 00-1.06 1.06L8.94 10l-3.72 3.72a.75.75 0 101.06 1.06L10 11.06l3.72 3.72a.75.75 0 101.06-1.06L11.06 10l3.72-3.72a.75.75 0 00-1.06-1.06L10 8.94 6.28 5.22z" />
                </svg>
              </button>
            </div>

            {/* User & Context Switchers (inline dropdowns for mobile) */}
            {user && (
              <div className="rounded-xl border border-outline-variant/60 bg-surface-low p-3 space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <p className="truncate text-xs font-semibold text-ink">{user.username}</p>
                    <p className="truncate text-[11px] text-ink-muted">{activeCompanyName}</p>
                  </div>
                  <Badge
                    tone={user.isGurukulAdmin ? 'brand' : 'tertiary'}
                    className="whitespace-nowrap shrink-0"
                  >
                    {user.isGurukulAdmin ? 'GURUKUL ADMIN' : user.access}
                  </Badge>
                </div>

                {user.isContextSwitched && (
                  <Badge tone="warning" className="whitespace-nowrap">
                    Context Switched
                  </Badge>
                )}

                {user.canSwitchContext && (
                  <div className="space-y-2 pt-1 border-t border-outline-variant/40">
                    <SearchableDropdown
                      label="Company"
                      ariaLabel="Mobile Switch Company Context"
                      options={companyOptions}
                      value={String(user.companyId ?? user.homeCompanyId ?? 1)}
                      onChange={(val) => {
                        void handleContextChange(val)
                        setMobileOpen(false)
                      }}
                      searchPlaceholder="Search company..."
                      disabled={switching}
                      minWidthClass="w-full"
                      inline
                    />

                    <div>
                      <button
                        type="button"
                        aria-label="Mobile Switch Access Level"
                        aria-expanded={mobileAccessOpen}
                        disabled={switching}
                        onClick={() => setMobileAccessOpen((prev) => !prev)}
                        className="flex w-full items-center justify-between gap-2 rounded-lg border border-outline-variant/80 bg-surface-lowest px-3 py-2 text-left text-xs transition-colors hover:border-brand/60 cursor-pointer disabled:opacity-50"
                      >
                        <span className="font-medium text-ink-muted">
                          Access:{' '}
                          <span className="font-semibold text-ink">
                            {ACCESS_LABELS[user.access as Exclude<AccessRole, 'TEMP'>]?.label ??
                              user.access}
                          </span>
                        </span>
                        <svg
                          viewBox="0 0 20 20"
                          fill="currentColor"
                          className={`h-4 w-4 shrink-0 text-ink-muted transition-transform duration-150 ${
                            mobileAccessOpen ? 'rotate-180 text-brand' : ''
                          }`}
                          aria-hidden="true"
                        >
                          <path
                            fillRule="evenodd"
                            d="M5.23 7.21a.75.75 0 011.06.02L10 11.168l3.71-3.938a.75.75 0 111.08 1.04l-4.25 4.5a.75.75 0 01-1.08 0l-4.25-4.5a.75.75 0 01.02-1.06z"
                            clipRule="evenodd"
                          />
                        </svg>
                      </button>

                      {mobileAccessOpen && (
                        <div
                          role="listbox"
                          aria-label="Mobile Switch Access Level"
                          className="mt-1.5 w-full rounded-xl border border-outline-variant/80 bg-surface-lowest p-1.5 space-y-0.5 shadow-sm animate-slide-down"
                        >
                          {accessOptions.map((opt) => {
                            const active = opt.value === user.access
                            return (
                              <button
                                key={opt.value}
                                type="button"
                                role="option"
                                aria-selected={active}
                                onClick={() => {
                                  setMobileAccessOpen(false)
                                  setMobileOpen(false)
                                  void handleAccessChange(opt.value)
                                }}
                                className={`flex w-full items-center justify-between gap-2 rounded-lg px-2.5 py-2 text-left text-xs transition-colors cursor-pointer ${
                                  active
                                    ? 'bg-tertiary-container text-on-tertiary-container'
                                    : 'text-ink hover:bg-surface-container'
                                }`}
                              >
                                <div className="min-w-0">
                                  <p className="truncate font-semibold">{opt.label}</p>
                                  <p
                                    className={`truncate text-[11px] ${
                                      active ? 'text-on-tertiary-container/80' : 'text-ink-muted'
                                    }`}
                                  >
                                    {opt.sublabel}
                                  </p>
                                </div>
                                {opt.badge && (
                                  <span className="rounded bg-surface-container px-1.5 py-0.5 font-mono text-[10px] font-semibold text-ink-muted shrink-0">
                                    {opt.badge}
                                  </span>
                                )}
                              </button>
                            )
                          })}
                        </div>
                      )}
                    </div>
                  </div>
                )}
              </div>
            )}

            {/* Navigation Links */}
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

            {/* Workspace Utilities (moved from top bar on mobile) */}
            <div className="border-t border-outline-variant/50 pt-4 space-y-3">
              <p className="px-1 text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                Workspace Tools
              </p>
              <div className="flex flex-wrap items-center gap-2">
                <CommandPalette />
                <PomodoroTimer />
                <GuidedTour />
                <ThemeToggle />
              </div>
            </div>

            {/* Sign Out */}
            {user && (
              <div className="mt-auto border-t border-outline-variant/50 pt-3">
                <Button
                  variant="outline"
                  className="w-full justify-center py-2 text-xs"
                  onClick={() => {
                    setMobileOpen(false)
                    logout()
                  }}
                >
                  Sign Out
                </Button>
              </div>
            )}
          </aside>
        </div>
      )}

      {/* Main workspace */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-30 h-16 border-b border-outline-variant/60 bg-surface-lowest/90 backdrop-blur px-4 sm:px-6 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="flex lg:hidden h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-brand-container text-white font-display font-bold text-base shadow-sm">
              G
            </div>
            <span className="lg:hidden font-display text-sm font-bold text-ink truncate">
              Gurukul Tutor
            </span>
            <span className="text-xs font-medium text-ink-muted hidden lg:inline">
              Gurukul Learning Workspace
            </span>
          </div>

          <div className="flex items-center gap-2 sm:gap-2.5 shrink-0">
            <div className="hidden lg:flex items-center gap-2.5">
              {user?.canSwitchContext && (
                <SearchableDropdown
                  label="Company"
                  ariaLabel="Switch Company Context"
                  options={companyOptions}
                  value={String(user.companyId ?? user.homeCompanyId ?? 1)}
                  onChange={(val) => void handleContextChange(val)}
                  searchPlaceholder="Search company..."
                  disabled={switching}
                  minWidthClass="min-w-[180px]"
                />
              )}
              <CommandPalette />
              <PomodoroTimer />
              <GuidedTour />
              <ThemeToggle />
            </div>

            <NotificationBell />

            {user && (
              <div className="hidden lg:flex items-center gap-2 border-l border-outline-variant/60 pl-2.5">
                {user.canSwitchContext ? (
                  <div ref={accessMenuRef} className="relative">
                    <button
                      type="button"
                      aria-label="Switch Access Level"
                      aria-haspopup="listbox"
                      aria-expanded={accessMenuOpen}
                      disabled={switching}
                      onClick={() => setAccessMenuOpen((prev) => !prev)}
                      className="flex items-center gap-2 rounded-lg border border-outline-variant/70 bg-surface-low px-2.5 py-1 text-left transition-colors hover:border-brand/60 hover:bg-surface-container focus:outline-none focus:ring-2 focus:ring-brand/30 cursor-pointer disabled:opacity-50"
                    >
                      <span className="max-w-[120px] truncate text-xs font-semibold text-ink">
                        {user.username}
                      </span>
                      <Badge
                        tone={user.isGurukulAdmin ? 'brand' : 'tertiary'}
                        className="whitespace-nowrap shrink-0"
                      >
                        {user.isGurukulAdmin ? 'GURUKUL ADMIN' : user.access}
                      </Badge>
                      <svg
                        viewBox="0 0 20 20"
                        fill="currentColor"
                        className={`h-3.5 w-3.5 shrink-0 text-ink-muted transition-transform duration-150 ${
                          accessMenuOpen ? 'rotate-180 text-brand' : ''
                        }`}
                        aria-hidden="true"
                      >
                        <path
                          fillRule="evenodd"
                          d="M5.23 7.21a.75.75 0 011.06.02L10 11.168l3.71-3.938a.75.75 0 111.08 1.04l-4.25 4.5a.75.75 0 01-1.08 0l-4.25-4.5a.75.75 0 01.02-1.06z"
                          clipRule="evenodd"
                        />
                      </svg>
                    </button>

                    {accessMenuOpen && (
                      <div
                        role="listbox"
                        aria-label="Switch Access Level"
                        className="absolute right-0 z-50 mt-2 w-64 origin-top-right rounded-xl border border-outline-variant bg-surface-lowest p-1.5 shadow-xl space-y-0.5 animate-slide-down"
                      >
                        <p className="px-2.5 py-1 text-[10px] font-semibold uppercase tracking-wider text-ink-muted">
                          Switch Access Level
                        </p>
                        {accessOptions.map((opt) => {
                          const active = opt.value === user.access
                          return (
                            <button
                              key={opt.value}
                              type="button"
                              role="option"
                              aria-selected={active}
                              onClick={() => {
                                setAccessMenuOpen(false)
                                void handleAccessChange(opt.value)
                              }}
                              className={`flex w-full items-center justify-between gap-2 rounded-lg px-2.5 py-2 text-left text-xs transition-colors duration-100 cursor-pointer ${
                                active
                                  ? 'bg-tertiary-container text-on-tertiary-container'
                                  : 'text-ink hover:bg-surface-container'
                              }`}
                            >
                              <div className="min-w-0">
                                <p className="truncate font-semibold">{opt.label}</p>
                                <p
                                  className={`truncate text-[11px] ${
                                    active ? 'text-on-tertiary-container/80' : 'text-ink-muted'
                                  }`}
                                >
                                  {opt.sublabel}
                                </p>
                              </div>
                              {opt.badge && (
                                <span
                                  className={`rounded px-1.5 py-0.5 font-mono text-[10px] font-semibold shrink-0 ${
                                    active
                                      ? 'bg-surface-lowest/70 text-on-tertiary-container'
                                      : 'bg-surface-container text-ink-muted'
                                  }`}
                                >
                                  {opt.badge}
                                </span>
                              )}
                            </button>
                          )
                        })}
                      </div>
                    )}
                  </div>
                ) : (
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
                )}
                <Button
                  variant="outline"
                  className="px-3 py-1.5 text-xs whitespace-nowrap"
                  onClick={logout}
                >
                  Sign Out
                </Button>
              </div>
            )}

            <button
              type="button"
              aria-label={mobileOpen ? 'Close navigation menu' : 'Open navigation menu'}
              aria-expanded={mobileOpen}
              onClick={() => setMobileOpen((prev) => !prev)}
              className="lg:hidden inline-flex h-9 w-9 items-center justify-center rounded-lg border border-outline-variant bg-surface-low text-ink hover:bg-surface-container focus:outline-none focus:ring-2 focus:ring-brand/30 cursor-pointer transition-colors"
            >
              {mobileOpen ? (
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2} className="h-5 w-5" aria-hidden="true">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M6 18L18 6M6 6l12 12" />
                </svg>
              ) : (
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2} className="h-5 w-5" aria-hidden="true">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M4 6h16M4 12h16M4 18h16" />
                </svg>
              )}
            </button>
          </div>
        </header>

        <main className="flex-1 max-w-[1440px] w-full mx-auto p-4 sm:p-6 lg:p-8">
          <div key={location.pathname} className="animate-page-enter">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  )
}
