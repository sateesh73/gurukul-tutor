import {
  Children,
  isValidElement,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ChangeEvent,
  type InputHTMLAttributes,
  type ReactNode,
  type SelectHTMLAttributes,
} from 'react'

interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  label: string
  error?: string
}

export function Input({ label, error, className = '', id, ...props }: InputProps) {
  const inputId = id || label.toLowerCase().replace(/\s+/g, '-')
  return (
    <div className="space-y-1.5">
      <label htmlFor={inputId} className="block text-xs font-semibold text-ink-muted tracking-wide">
        {label}
      </label>
      <input
        id={inputId}
        className={`w-full rounded-lg border border-outline-variant bg-surface-lowest px-3.5 py-2 text-sm text-ink placeholder:text-outline focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20 transition-all duration-120 ${className}`}
        {...props}
      />
      {error && <p className="text-xs text-danger">{error}</p>}
    </div>
  )
}

interface ParsedOption {
  value: string
  label: string
  disabled?: boolean
}

function extractOptions(children: ReactNode): ParsedOption[] {
  const result: ParsedOption[] = []
  Children.forEach(children, (child) => {
    if (!isValidElement(child)) return
    if (child.type === 'option') {
      const props = child.props as { value?: string | number; children?: ReactNode; disabled?: boolean }
      const labelText =
        typeof props.children === 'string' || typeof props.children === 'number'
          ? String(props.children)
          : Children.toArray(props.children).join('')
      const val = props.value !== undefined ? String(props.value) : labelText
      result.push({ value: val, label: labelText, disabled: props.disabled })
    } else {
      const props = child.props as { children?: ReactNode }
      if (props?.children) {
        result.push(...extractOptions(props.children))
      }
    }
  })
  return result
}

interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string
}

export function Select({
  label,
  children,
  className = '',
  id,
  value,
  defaultValue,
  onChange,
  disabled = false,
  'aria-label': ariaLabel,
}: SelectProps) {
  const selectId = id || label.toLowerCase().replace(/\s+/g, '-')
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement>(null)

  const options = useMemo(() => extractOptions(children), [children])
  const currentValue = value !== undefined ? String(value) : defaultValue !== undefined ? String(defaultValue) : options[0]?.value ?? ''
  const selected = useMemo(
    () => options.find((opt) => opt.value === currentValue) || options[0],
    [options, currentValue],
  )

  useEffect(() => {
    if (!open) return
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
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  const handleSelect = (nextVal: string) => {
    setOpen(false)
    if (onChange) {
      onChange({ target: { value: nextVal } } as ChangeEvent<HTMLSelectElement>)
    }
  }

  return (
    <div ref={containerRef} className="relative space-y-1.5">
      <label htmlFor={selectId} className="block text-xs font-semibold text-ink-muted tracking-wide">
        {label}
      </label>
      <button
        id={selectId}
        type="button"
        aria-label={ariaLabel}
        aria-haspopup="listbox"
        aria-expanded={open}
        disabled={disabled}
        onClick={() => setOpen((prev) => !prev)}
        className={`flex w-full items-center justify-between gap-2 rounded-lg border border-outline-variant bg-surface-lowest px-3.5 py-2 text-left text-sm text-ink focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20 transition-all duration-120 disabled:opacity-50 cursor-pointer ${className}`}
      >
        <span className="truncate">{selected ? selected.label : 'Select'}</span>
        <svg
          viewBox="0 0 20 20"
          fill="currentColor"
          className={`h-4 w-4 shrink-0 text-ink-muted transition-transform duration-150 ${open ? 'rotate-180 text-brand' : ''}`}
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
          role="listbox"
          aria-label={ariaLabel || label}
          className="absolute left-0 right-0 z-50 mt-1 max-h-60 overflow-y-auto rounded-xl border border-outline-variant bg-surface-lowest p-1.5 shadow-xl space-y-0.5"
        >
          {options.map((opt) => {
            const active = opt.value === currentValue
            return (
              <button
                key={`${opt.value}-${opt.label}`}
                type="button"
                role="option"
                aria-selected={active}
                disabled={opt.disabled}
                onClick={() => handleSelect(opt.value)}
                className={`flex w-full items-center justify-between gap-2 rounded-lg px-3 py-2 text-left text-sm transition-colors duration-100 cursor-pointer disabled:opacity-50 ${
                  active
                    ? 'bg-tertiary-container text-on-tertiary-container font-semibold'
                    : 'text-ink hover:bg-surface-container'
                }`}
              >
                <span className="truncate">{opt.label}</span>
                {active && (
                  <svg viewBox="0 0 20 20" fill="currentColor" className="h-4 w-4 shrink-0" aria-hidden="true">
                    <path
                      fillRule="evenodd"
                      d="M16.704 4.153a.75.75 0 01.143 1.052l-8 10.5a.75.75 0 01-1.127.075l-4.5-4.5a.75.75 0 011.06-1.06l3.894 3.893 7.48-9.817a.75.75 0 011.05-.143z"
                      clipRule="evenodd"
                    />
                  </svg>
                )}
              </button>
            )
          })}
        </div>
      )}
    </div>
  )
}
