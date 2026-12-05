import { clsx } from 'clsx'

export function Spinner({ className }: { className?: string }) {
  return (
    <div className={clsx(
      'inline-block w-5 h-5 border-2 border-[var(--color-border)] border-t-[var(--color-primary)] rounded-full animate-spin',
      className
    )} />
  )
}

export function PageLoader() {
  return (
    <div className="flex items-center justify-center h-64">
      <Spinner className="w-8 h-8" />
    </div>
  )
}

export function ErrorMessage({ message }: { message: string }) {
  return (
    <div className="rounded-lg border border-red-800 bg-red-900/20 p-4 text-red-300 text-sm">
      {message}
    </div>
  )
}
