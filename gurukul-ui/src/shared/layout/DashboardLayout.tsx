import { useState } from 'react'
import { NavLink, Outlet } from 'react-router'
import { Badge } from '../components/Badge'
import { Button } from '../components/Button'
import { ThemeToggle } from '../components/ThemeToggle'
import { useAuth } from '../../modules/auth/AuthContext'

interface NavItem {
  to: string
  label: string
  visible: boolean
}

export function DashboardLayout() {
  const { user, logout } = useAuth()
  const [mobileOpen, setMobileOpen] = useState(false)

  const navItems: NavItem[] = [
    {
      to: '/admin/dashboard',
      label: 'Gurukul Admin',
      visible: Boolean(user?.isGurukulAdmin),
    },
    {
      to: '/company/dashboard',
      label: 'Company Admin',
      visible: Boolean(user?.isCompanyAdmin || user?.isGurukulAdmin),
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
    <div className="flex h-full flex-col justify-between p-4">
      <div className="space-y-6">
        <div className="flex items-center gap-3 px-2 pt-1">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-container text-white font-display font-bold text-lg">
            G
          </div>
          <div>
            <p className="font-display text-sm font-bold text-ink leading-tight">Gurukul Tutor</p>
            <p className="font-mono text-[11px] text-ink-muted">Clarity Academic</p>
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
      </div>

      {user && (
        <div className="rounded-xl border border-outline-variant/60 bg-surface-low p-3.5 space-y-2.5">
          <div className="flex items-center justify-between gap-2">
            <span className="truncate text-sm font-semibold text-ink">{user.username}</span>
            <Badge tone={user.isGurukulAdmin ? 'brand' : 'tertiary'}>
              {user.isGurukulAdmin ? 'GURUKUL ADMIN' : `${user.access} · L${user.accessLevel}`}
            </Badge>
          </div>
          <p className="font-mono text-[11px] text-ink-muted">
            company_id: {user.companyId ?? 'N/A'}
          </p>
          <Button variant="outline" className="w-full py-1.5 text-xs" onClick={logout}>
            Sign Out
          </Button>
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
        <header className="h-16 border-b border-outline-variant/60 bg-surface-lowest/80 backdrop-blur px-6 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden rounded-lg border border-outline-variant px-2.5 py-1.5 text-xs font-semibold text-ink"
            >
              Menu
            </button>
            <span className="text-xs font-mono text-ink-muted hidden sm:inline">
              Multi-Tenant Platform · auth:8040 · course:8041 · subscription:8042 · quiz:8043
            </span>
          </div>
          <div className="flex items-center gap-3">
            <ThemeToggle />
          </div>
        </header>

        <main className="flex-1 max-w-[1440px] w-full mx-auto p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
