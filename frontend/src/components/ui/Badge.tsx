import { clsx } from 'clsx'
import type { ServerStatus, VmStatus } from '@/types'

const serverColors: Record<ServerStatus, string> = {
  REQUESTED:     'bg-slate-700 text-slate-200',
  APPROVED:      'bg-blue-900/60 text-blue-300',
  ORDERED:       'bg-indigo-900/60 text-indigo-300',
  DELIVERED:     'bg-cyan-900/60 text-cyan-300',
  INSTALLED:     'bg-teal-900/60 text-teal-300',
  ACTIVE:        'bg-emerald-900/60 text-emerald-300',
  MAINTENANCE:   'bg-amber-900/60 text-amber-300',
  SUSPENDED:     'bg-orange-900/60 text-orange-300',
  DECOMMISSIONED:'bg-red-900/60 text-red-300',
}

const vmColors: Record<VmStatus, string> = {
  CREATING:  'bg-blue-900/60 text-blue-300',
  ACTIVE:    'bg-emerald-900/60 text-emerald-300',
  SUSPENDED: 'bg-amber-900/60 text-amber-300',
  DELETED:   'bg-red-900/60 text-red-300',
}

interface BadgeProps {
  children: React.ReactNode
  variant?: 'default' | 'success' | 'warning' | 'danger' | 'info' | 'muted'
  className?: string
}

export function Badge({ children, variant = 'default', className }: BadgeProps) {
  const variants = {
    default: 'bg-slate-700 text-slate-200',
    success: 'bg-emerald-900/60 text-emerald-300',
    warning: 'bg-amber-900/60 text-amber-300',
    danger:  'bg-red-900/60 text-red-300',
    info:    'bg-blue-900/60 text-blue-300',
    muted:   'bg-slate-800 text-slate-400',
  }
  return (
    <span className={clsx(
      'inline-flex items-center px-2 py-0.5 rounded text-xs font-medium',
      variants[variant], className
    )}>
      {children}
    </span>
  )
}

export function ServerStatusBadge({ status }: { status: ServerStatus }) {
  return (
    <span className={clsx(
      'inline-flex items-center px-2 py-0.5 rounded text-xs font-medium',
      serverColors[status]
    )}>
      {status}
    </span>
  )
}

export function VmStatusBadge({ status }: { status: VmStatus }) {
  return (
    <span className={clsx(
      'inline-flex items-center px-2 py-0.5 rounded text-xs font-medium',
      vmColors[status]
    )}>
      {status}
    </span>
  )
}
