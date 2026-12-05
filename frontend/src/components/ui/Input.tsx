import { clsx } from 'clsx'
import type { InputHTMLAttributes } from 'react'

interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  label?: string
  error?: string
}

export function Input({ label, error, className, id, ...props }: InputProps) {
  return (
    <div className="flex flex-col gap-1.5">
      {label && (
        <label htmlFor={id} className="text-xs font-medium text-[var(--color-text-muted)]">
          {label}
        </label>
      )}
      <input
        id={id}
        className={clsx(
          'w-full rounded-lg border bg-[var(--color-surface-2)] px-3 py-2 text-sm',
          'text-[var(--color-text)] placeholder:text-[var(--color-text-muted)]',
          'outline-none transition-colors',
          error
            ? 'border-red-700 focus:border-red-500'
            : 'border-[var(--color-border)] focus:border-[var(--color-primary)]',
          className
        )}
        {...props}
      />
      {error && <p className="text-xs text-red-400">{error}</p>}
    </div>
  )
}
