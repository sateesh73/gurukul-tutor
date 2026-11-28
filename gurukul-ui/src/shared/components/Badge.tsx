import type { ReactNode } from 'react'

type BadgeTone = 'neutral' | 'brand' | 'success' | 'warning' | 'error' | 'tertiary'

const toneClasses: Record<BadgeTone, string> = {
  neutral: 'bg-surface-container text-ink-muted border-outline-variant/50',
  brand: 'bg-secondary-container text-on-secondary-container border-transparent',
  success: 'bg-success-container text-on-success-container border-transparent',
  warning: 'bg-warning-container text-on-warning-container border-transparent',
  error: 'bg-danger-container text-on-danger-container border-transparent',
  tertiary: 'bg-tertiary-container text-on-tertiary-container border-transparent',
}

export function Badge({
  children,
  tone = 'neutral',
  className = '',
}: {
  children: ReactNode
  tone?: BadgeTone
  className?: string
}) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold tracking-wide ${toneClasses[tone]} ${className}`}
    >
      {children}
    </span>
  )
}
