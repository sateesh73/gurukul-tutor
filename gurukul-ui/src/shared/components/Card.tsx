import type { ReactNode } from 'react'

interface CardProps {
  children: ReactNode
  className?: string
  tone?: 'lowest' | 'low' | 'container'
}

const toneMap = {
  lowest: 'bg-surface-lowest',
  low: 'bg-surface-low',
  container: 'bg-surface-container',
}

export function Card({ children, className = '', tone = 'lowest' }: CardProps) {
  return (
    <div
      className={`rounded-xl border border-outline-variant/60 p-6 transition-colors duration-120 ${toneMap[tone]} ${className}`}
    >
      {children}
    </div>
  )
}
