import type { ButtonHTMLAttributes, ReactNode } from 'react'

type Variant = 'primary' | 'secondary' | 'outline' | 'ghost' | 'danger'

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant
  children: ReactNode
}

const variantStyles: Record<Variant, string> = {
  primary:
    'bg-brand-container text-white hover:opacity-90 border border-transparent shadow-xs',
  secondary:
    'bg-secondary-container text-on-secondary-container hover:opacity-90 border border-transparent',
  outline:
    'bg-transparent text-ink border border-outline-variant hover:bg-surface-container',
  ghost: 'bg-transparent text-ink-muted hover:text-ink hover:bg-surface-container',
  danger: 'bg-danger-container text-on-danger-container hover:opacity-90 border border-transparent',
}

export function Button({ variant = 'primary', className = '', children, ...props }: ButtonProps) {
  return (
    <button
      className={`inline-flex items-center justify-center gap-2 rounded-lg px-4 py-2 text-sm font-semibold transition-all duration-120 ease-out disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer ${variantStyles[variant]} ${className}`}
      {...props}
    >
      {children}
    </button>
  )
}
