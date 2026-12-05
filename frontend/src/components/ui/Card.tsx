import { clsx } from 'clsx'
import type { ReactNode } from 'react'

interface CardProps {
  children: ReactNode
  className?: string
  padding?: 'none' | 'sm' | 'md' | 'lg'
}

export function Card({ children, className, padding = 'md' }: CardProps) {
  const pads = { none: '', sm: 'p-3', md: 'p-5', lg: 'p-7' }
  return (
    <div className={clsx(
      'rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)]',
      pads[padding], className
    )}>
      {children}
    </div>
  )
}

export function CardHeader({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div className={clsx('flex items-center justify-between mb-4', className)}>
      {children}
    </div>
  )
}

export function CardTitle({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <h3 className={clsx('text-sm font-semibold text-[var(--color-text)]', className)}>
      {children}
    </h3>
  )
}
