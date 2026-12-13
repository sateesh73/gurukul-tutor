import { useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { notificationApi, type NotificationDto } from './notificationApi'

export function NotificationBell() {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [unreadCount, setUnreadCount] = useState(0)
  const [items, setItems] = useState<NotificationDto[]>([])
  const containerRef = useRef<HTMLDivElement | null>(null)

  const loadInbox = useCallback(async () => {
    try {
      const inbox = await notificationApi.getInbox()
      setUnreadCount(inbox.unreadCount)
      setItems(inbox.items)
    } catch {
      // Ignore transient polling failures
    }
  }, [])

  useEffect(() => {
    void loadInbox()
    const timer = window.setInterval(() => void loadInbox(), 20000)
    return () => window.clearInterval(timer)
  }, [loadInbox])

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', onDocClick)
    return () => document.removeEventListener('mousedown', onDocClick)
  }, [])

  const handleOpenItem = async (item: NotificationDto) => {
    if (!item.read) {
      await notificationApi.markRead(item.notificationId).catch(() => undefined)
      setUnreadCount((c) => Math.max(0, c - 1))
      setItems((prev) =>
        prev.map((n) => (n.notificationId === item.notificationId ? { ...n, read: true } : n)),
      )
    }
    setOpen(false)
    if (item.linkPath) {
      navigate(item.linkPath)
    }
  }

  const handleMarkAllRead = async () => {
    await notificationApi.markAllRead().catch(() => undefined)
    setUnreadCount(0)
    setItems((prev) => prev.map((n) => ({ ...n, read: true })))
  }

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        aria-label="Notifications"
        onClick={() => {
          setOpen((v) => !v)
          if (!open) void loadInbox()
        }}
        className="relative flex items-center justify-center rounded-lg border border-outline-variant bg-surface-low px-2.5 py-1.5 text-sm text-ink hover:bg-surface-container cursor-pointer transition-colors"
      >
        <span>🔔</span>
        {unreadCount > 0 && (
          <span className="ml-1.5 rounded-full bg-brand-container px-1.5 py-0.5 font-mono text-[10px] font-bold text-white">
            {unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 mt-2 w-[min(90vw,20rem)] rounded-xl border border-outline-variant bg-surface-lowest shadow-xl z-50 overflow-hidden animate-slide-down">
          <div className="flex items-center justify-between border-b border-outline-variant/60 bg-surface-low px-3.5 py-2.5">
            <span className="font-display text-xs font-bold uppercase tracking-wider text-ink">
              Notifications ({unreadCount})
            </span>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={handleMarkAllRead}
                className="text-[11px] font-semibold text-brand hover:underline cursor-pointer"
              >
                Mark all read
              </button>
            )}
          </div>

          <div className="max-h-72 overflow-y-auto divide-y divide-outline-variant/40">
            {items.map((item) => (
              <button
                key={item.notificationId}
                type="button"
                onClick={() => void handleOpenItem(item)}
                className={`w-full text-left px-3.5 py-2.5 text-xs transition-colors cursor-pointer hover:bg-surface-container ${
                  item.read ? 'bg-surface-lowest text-ink-muted' : 'bg-tertiary-container/25 text-ink'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-ink truncate">{item.title}</span>
                  {!item.read && <span className="h-2 w-2 rounded-full bg-brand shrink-0" />}
                </div>
                <p className="mt-0.5 text-[11px] line-clamp-2">{item.message}</p>
              </button>
            ))}
            {items.length === 0 && (
              <p className="py-6 text-center text-xs text-ink-muted">No notifications yet.</p>
            )}
          </div>
        </div>
      )}
    </div>
  )
}
