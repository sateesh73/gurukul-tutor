import type { InputHTMLAttributes, SelectHTMLAttributes } from 'react'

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

interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string
}

export function Select({ label, children, className = '', id, ...props }: SelectProps) {
  const selectId = id || label.toLowerCase().replace(/\s+/g, '-')
  return (
    <div className="space-y-1.5">
      <label htmlFor={selectId} className="block text-xs font-semibold text-ink-muted tracking-wide">
        {label}
      </label>
      <select
        id={selectId}
        className={`w-full rounded-lg border border-outline-variant bg-surface-lowest px-3.5 py-2 text-sm text-ink focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20 transition-all duration-120 ${className}`}
        {...props}
      >
        {children}
      </select>
    </div>
  )
}
