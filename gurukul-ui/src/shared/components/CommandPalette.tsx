import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router'

interface CommandItem {
  id: string
  label: string
  hint: string
  to?: string
  action?: () => void
}

export function CommandPalette({ onToggleTheme }: { onToggleTheme?: () => void }) {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setOpen((v) => !v)
      } else if (e.key === 'Escape') {
        setOpen(false)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  const items = useMemo<CommandItem[]>(
    () => [
      { id: 'courses', label: 'Go to Courses & Materials', hint: '/courses', to: '/courses' },
      { id: 'notes', label: 'Go to Notes IDE & Search', hint: '/notes', to: '/notes' },
      { id: 'attendance', label: 'Go to Attendance, Calendar & 1-on-1 Slots', hint: '/attendance', to: '/attendance' },
      { id: 'chat', label: 'Go to Chat & Study Rooms', hint: '/chat', to: '/chat' },
      { id: 'studio', label: 'Go to Classroom Studio (Whiteboard, Video, Sandbox)', hint: '/studio', to: '/studio' },
      { id: 'quizzes', label: 'Go to Quizzes & Exams', hint: '/quizzes', to: '/quizzes' },
      { id: 'subs', label: 'Go to Products & Plans', hint: '/subscriptions', to: '/subscriptions' },
      ...(onToggleTheme
        ? [{ id: 'theme', label: 'Toggle Light / Dark Theme', hint: 'Theme', action: onToggleTheme }]
        : []),
    ],
    [onToggleTheme],
  )

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return items
    return items.filter(
      (i) => i.label.toLowerCase().includes(q) || i.hint.toLowerCase().includes(q),
    )
  }, [items, query])

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        title="Command Palette (Ctrl+K)"
        className="hidden sm:inline-flex items-center gap-1.5 rounded-lg border border-outline-variant bg-surface-low px-2.5 py-1.5 text-xs font-medium text-ink-muted hover:text-ink hover:bg-surface-container cursor-pointer"
      >
        <span>Quick Jump</span>
        <kbd className="rounded bg-surface-container px-1.5 py-0.5 font-mono text-[10px]">Ctrl+K</kbd>
      </button>

      {open && (
        <div
          className="fixed inset-0 z-50 flex items-start justify-center bg-black/50 pt-20 px-4"
          onClick={() => setOpen(false)}
        >
          <div
            className="w-full max-w-lg rounded-2xl border border-outline-variant bg-surface-lowest shadow-2xl overflow-hidden"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="border-b border-outline-variant/60 p-3">
              <input
                type="text"
                autoFocus
                placeholder="Type a command or page name..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                className="w-full bg-transparent text-sm text-ink placeholder:text-ink-muted focus:outline-none"
              />
            </div>
            <div className="max-h-72 overflow-y-auto p-1.5 space-y-0.5">
              {filtered.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    setOpen(false)
                    setQuery('')
                    if (item.to) navigate(item.to)
                    if (item.action) item.action()
                  }}
                  className="w-full flex items-center justify-between rounded-lg px-3 py-2 text-left text-xs text-ink hover:bg-surface-container cursor-pointer"
                >
                  <span className="font-medium">{item.label}</span>
                  <span className="font-mono text-[10px] text-ink-muted">{item.hint}</span>
                </button>
              ))}
              {filtered.length === 0 && (
                <p className="py-6 text-center text-xs text-ink-muted">No matching commands.</p>
              )}
            </div>
          </div>
        </div>
      )}
    </>
  )
}
