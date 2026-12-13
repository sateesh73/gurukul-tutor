import { useEffect, useId, useMemo, useRef, useState } from 'react'

export interface DropdownOption {
  value: string
  label: string
  sublabel?: string
  badge?: string
}

interface SearchableDropdownProps {
  label: string
  ariaLabel: string
  options: DropdownOption[]
  value: string
  onChange: (value: string) => void
  searchPlaceholder?: string
  disabled?: boolean
  minWidthClass?: string
  inline?: boolean
}

export function SearchableDropdown({
  label,
  ariaLabel,
  options,
  value,
  onChange,
  searchPlaceholder = 'Search...',
  disabled = false,
  minWidthClass = 'min-w-[190px]',
  inline = false,
}: SearchableDropdownProps) {
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const containerRef = useRef<HTMLDivElement>(null)
  const searchRef = useRef<HTMLInputElement>(null)
  const listId = useId()

  const selected = useMemo(
    () => options.find((opt) => opt.value === value) || options[0],
    [options, value],
  )

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return options
    return options.filter(
      (opt) =>
        opt.label.toLowerCase().includes(q) ||
        (opt.sublabel && opt.sublabel.toLowerCase().includes(q)) ||
        (opt.badge && opt.badge.toLowerCase().includes(q)),
    )
  }, [options, query])

  useEffect(() => {
    if (!open) {
      setQuery('')
      return
    }
    const focusTimer = window.setTimeout(() => searchRef.current?.focus(), 10)
    const handlePointerDown = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      window.clearTimeout(focusTimer)
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        aria-label={ariaLabel}
        aria-expanded={open}
        aria-controls={listId}
        disabled={disabled}
        onClick={() => setOpen((prev) => !prev)}
        className={`flex items-center justify-between gap-2.5 rounded-lg border border-outline-variant/80 bg-surface-lowest px-3 py-1.5 text-left text-xs transition-all duration-150 hover:border-brand/60 hover:bg-surface-low focus:outline-none focus:ring-2 focus:ring-brand/30 disabled:opacity-50 cursor-pointer ${minWidthClass}`}
      >
        <div className="min-w-0 flex items-center gap-1.5">
          <span className="text-[11px] font-medium text-ink-muted shrink-0">{label}:</span>
          <span className="truncate font-semibold text-ink">
            {selected ? selected.label : 'Select'}
          </span>
          {selected?.badge && (
            <span className="rounded bg-surface-container px-1.5 py-0.5 font-mono text-[10px] font-semibold text-ink-muted shrink-0">
              {selected.badge}
            </span>
          )}
        </div>
        <svg
          viewBox="0 0 20 20"
          fill="currentColor"
          className={`h-4 w-4 shrink-0 text-ink-muted transition-transform duration-150 ${
            open ? 'rotate-180 text-brand' : ''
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

      {open && (
        <div
          id={listId}
          role="listbox"
          aria-label={ariaLabel}
          className={
            inline
              ? 'mt-1.5 w-full rounded-xl border border-outline-variant/80 bg-surface-low p-2 shadow-sm animate-slide-down'
              : 'absolute right-0 z-50 mt-2 w-72 origin-top-right rounded-xl border border-outline-variant/80 bg-surface-lowest p-2 shadow-xl animate-slide-down'
          }
        >
          <div className="pb-2">
            <input
              ref={searchRef}
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={searchPlaceholder}
              aria-label={`${label} search`}
              className="w-full rounded-lg border border-outline-variant/70 bg-surface-low px-2.5 py-1.5 text-xs text-ink placeholder:text-ink-muted focus:border-brand focus:outline-none"
            />
          </div>

          <div className="max-h-60 overflow-y-auto space-y-0.5">
            {filtered.map((opt) => {
              const active = opt.value === value
              return (
                <button
                  key={opt.value}
                  type="button"
                  role="option"
                  aria-selected={active}
                  onClick={() => {
                    onChange(opt.value)
                    setOpen(false)
                  }}
                  className={`flex w-full items-center justify-between gap-2 rounded-lg px-2.5 py-2 text-left text-xs transition-colors duration-100 cursor-pointer ${
                    active
                      ? 'bg-tertiary-container text-on-tertiary-container'
                      : 'text-ink hover:bg-surface-container'
                  }`}
                >
                  <div className="min-w-0">
                    <p className="truncate font-semibold">{opt.label}</p>
                    {opt.sublabel && (
                      <p
                        className={`truncate text-[11px] ${
                          active ? 'text-on-tertiary-container/80' : 'text-ink-muted'
                        }`}
                      >
                        {opt.sublabel}
                      </p>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5 shrink-0">
                    {opt.badge && (
                      <span
                        className={`rounded px-1.5 py-0.5 font-mono text-[10px] font-semibold ${
                          active
                            ? 'bg-surface-lowest/70 text-on-tertiary-container'
                            : 'bg-surface-container text-ink-muted'
                        }`}
                      >
                        {opt.badge}
                      </span>
                    )}
                    {active && <span className="text-xs font-bold">✓</span>}
                  </div>
                </button>
              )
            })}
            {filtered.length === 0 && (
              <p className="px-2.5 py-4 text-center text-xs text-ink-muted">No matches found</p>
            )}
          </div>
        </div>
      )}
    </div>
  )
}
