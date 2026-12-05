import { useState, useRef, useEffect } from 'react'
import { NavLink, useNavigate, Link } from 'react-router-dom'
import { clsx } from 'clsx'
import {
  Server, LayoutDashboard, TrendingDown, Wrench,
  LogOut, User, ChevronRight, Users, Activity,
  ClipboardList, ShoppingCart, Cpu, ShieldAlert, Bell, Check, CheckCheck,
  Sun, Moon,
} from 'lucide-react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useAuth } from '@/context/AuthContext'
import { getRequests, getOrders, getNotifications, getUnreadCount, markNotificationRead, markAllNotificationsRead } from '@/lib/queries'

const nav = [
  { to: '/dashboard',    label: 'Dashboard',    icon: LayoutDashboard },
  { to: '/servers',      label: 'Servers',      icon: Server },
  { to: '/vms',          label: 'Virtual Machines', icon: Cpu },
  { to: '/requests',     label: 'Requests',     icon: ClipboardList },
  { to: '/procurement',  label: 'Procurement',  icon: ShoppingCart },
  { to: '/monitoring',   label: 'Monitoring',   icon: Activity },
  { to: '/depreciation', label: 'Depreciation', icon: TrendingDown },
  { to: '/maintenance',  label: 'Maintenance',  icon: Wrench },
  { to: '/users',        label: 'Users',        icon: Users },
  { to: '/security',     label: 'Security',     icon: ShieldAlert },
]

function NotificationBell({ externalOpen, onOpenChange }: { externalOpen: boolean; onOpenChange: (v: boolean) => void }) {
  const qc = useQueryClient()
  const ref = useRef<HTMLDivElement>(null)

  const { data: countData } = useQuery({
    queryKey: ['notifications-count'],
    queryFn: getUnreadCount,
    refetchInterval: 30_000,
    throwOnError: false,
  })

  const { data: notifications } = useQuery({
    queryKey: ['notifications'],
    queryFn: getNotifications,
    enabled: externalOpen,
    throwOnError: false,
  })

  const markRead = useMutation({
    mutationFn: markNotificationRead,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['notifications'] })
      qc.invalidateQueries({ queryKey: ['notifications-count'] })
    },
  })

  const markAll = useMutation({
    mutationFn: markAllNotificationsRead,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['notifications'] })
      qc.invalidateQueries({ queryKey: ['notifications-count'] })
    },
  })

  // Close on outside click
  useEffect(() => {
    const handler = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) onOpenChange(false)
    }
    document.addEventListener('mousedown', handler)
    return () => document.removeEventListener('mousedown', handler)
  }, [onOpenChange])

  const unread = countData?.count ?? 0

  return (
    <div ref={ref} className="relative">
      <button
        onClick={() => onOpenChange(!externalOpen)}
        className="relative p-1.5 rounded-lg text-[var(--color-text-muted)] hover:text-[var(--color-text)] hover:bg-[var(--color-surface-2)] transition-colors"
        title="Notifications"
      >
        <Bell size={15} />
        {unread > 0 && (
          <span className="absolute -top-0.5 -right-0.5 min-w-[16px] h-4 px-0.5 rounded-full bg-red-500 text-white text-[9px] font-bold flex items-center justify-center leading-none">
            {unread > 9 ? '9+' : unread}
          </span>
        )}
      </button>

      {externalOpen && (
        <div className="absolute bottom-10 left-0 w-80 bg-[var(--color-surface)] border border-[var(--color-border)] rounded-xl shadow-xl z-50 overflow-hidden">
          <div className="flex items-center justify-between px-4 py-3 border-b border-[var(--color-border)]">
            <span className="text-xs font-semibold text-[var(--color-text)]">Notifications</span>
            {unread > 0 && (
              <button
                onClick={() => markAll.mutate()}
                className="flex items-center gap-1 text-[10px] text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] transition-colors"
              >
                <CheckCheck size={11} /> Mark all read
              </button>
            )}
          </div>

          <div className="max-h-72 overflow-y-auto">
            {!notifications || notifications.length === 0 ? (
              <div className="px-4 py-6 text-center text-xs text-[var(--color-text-muted)]">
                No notifications
              </div>
            ) : notifications.map(n => (
              <div
                key={n.id}
                className={clsx(
                  'flex gap-3 px-4 py-3 border-b border-[var(--color-border)]/50 last:border-0',
                  !n.read && 'bg-[var(--color-primary)]/5'
                )}
              >
                <div className="flex-1 min-w-0">
                  <div className="flex items-start justify-between gap-2">
                    <p className={clsx('text-xs font-medium leading-snug', n.read ? 'text-[var(--color-text-muted)]' : 'text-[var(--color-text)]')}>
                      {n.title}
                    </p>
                    {!n.read && (
                      <button
                        onClick={() => markRead.mutate(n.id)}
                        className="shrink-0 text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors mt-0.5"
                        title="Mark read"
                      >
                        <Check size={11} />
                      </button>
                    )}
                  </div>
                  <p className="text-[11px] text-[var(--color-text-muted)] mt-0.5 leading-snug">{n.message}</p>
                  <p className="text-[10px] text-[var(--color-text-muted)]/60 mt-1">
                    {new Date(n.createdAt).toLocaleString()}
                  </p>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}

export function Sidebar() {
  const { username, logout } = useAuth()
  const navigate = useNavigate()
  const [notifOpen, setNotifOpen] = useState(false)
  const [isDark, setIsDark] = useState(() => {
    const saved = localStorage.getItem('theme')
    return saved ? saved === 'dark' : true
  })

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', isDark ? 'dark' : 'light')
    localStorage.setItem('theme', isDark ? 'dark' : 'light')
  }, [isDark])

  const { data: requests } = useQuery({
    queryKey: ['requests'],
    queryFn: getRequests,
    staleTime: 30_000,
    throwOnError: false,
  })

  const { data: orders } = useQuery({
    queryKey: ['orders'],
    queryFn: getOrders,
    staleTime: 30_000,
    throwOnError: false,
  })

  const { data: countData } = useQuery({
    queryKey: ['notifications-count'],
    queryFn: getUnreadCount,
    refetchInterval: 30_000,
    throwOnError: false,
  })

  const pendingCount = requests?.filter(
    r => r.status === 'SUBMITTED' || r.status === 'REVIEWING'
  ).length ?? 0

  const draftOrderCount = orders?.filter(o => o.status === 'DRAFT').length ?? 0
  const unreadCount = countData?.count ?? 0

  const handleLogout = async () => {
    await logout()
    navigate('/login')
  }

  return (
    <aside className="flex flex-col w-56 min-h-screen bg-[var(--color-surface)] border-r border-[var(--color-border)] shrink-0">
      {/* Logo */}
      <div className="flex items-center gap-2.5 px-5 h-16 border-b border-[var(--color-border)]">
        <div className="w-7 h-7 rounded-lg bg-[var(--color-primary)] flex items-center justify-center">
          <Server size={14} className="text-white" />
        </div>
        <div>
          <div className="text-sm font-semibold leading-none text-[var(--color-text)]">AssetManager</div>
          <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5">IT Infrastructure</div>
        </div>
      </div>

      {/* Nav */}
      <nav className="flex-1 px-3 py-4 space-y-0.5">
        {nav.map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            className={({ isActive }) => clsx(
              'flex items-center gap-2.5 px-3 py-2 rounded-lg text-sm font-medium transition-colors group',
              isActive
                ? 'bg-[var(--color-primary)]/15 text-[var(--color-primary-hover)]'
                : 'text-[var(--color-text-muted)] hover:bg-[var(--color-surface-2)] hover:text-[var(--color-text)]'
            )}
          >
            {({ isActive }) => (
              <>
                <Icon size={16} className={isActive ? 'text-[var(--color-primary)]' : ''} />
                <span className="flex-1">{label}</span>
                {to === '/requests' && pendingCount > 0 && (
                  <span className="text-[10px] font-bold leading-none px-1.5 py-0.5 rounded-full bg-amber-500/20 text-amber-400 border border-amber-500/30">
                    {pendingCount}
                  </span>
                )}
                {to === '/procurement' && draftOrderCount > 0 && (
                  <span className="text-[10px] font-bold leading-none px-1.5 py-0.5 rounded-full bg-amber-500/20 text-amber-400 border border-amber-500/30">
                    {draftOrderCount}
                  </span>
                )}
                {isActive && !(to === '/requests' && pendingCount > 0) && !(to === '/procurement' && draftOrderCount > 0) && (
                  <ChevronRight size={12} className="text-[var(--color-primary)]" />
                )}
              </>
            )}
          </NavLink>
        ))}
      </nav>

      {/* User */}
      <div className="px-3 py-4 border-t border-[var(--color-border)]">
        {unreadCount > 0 && (
          <button
            onClick={() => setNotifOpen(true)}
            className="w-full flex items-center gap-2 px-3 py-2 mb-2 rounded-lg bg-red-500/10 border border-red-500/30 text-red-400 hover:bg-red-500/20 transition-colors text-xs font-medium"
          >
            <Bell size={13} className="shrink-0" />
            <span className="flex-1 text-left">{unreadCount} unread notification{unreadCount > 1 ? 's' : ''}</span>
            <span className="shrink-0 font-bold bg-red-500 text-white rounded-full px-1.5 py-0.5 text-[10px] leading-none">
              {unreadCount > 9 ? '9+' : unreadCount}
            </span>
          </button>
        )}
        <div className="flex items-center gap-2.5 px-3 py-2 rounded-lg bg-[var(--color-surface-2)]">
          <Link
            to="/profile"
            className="flex items-center gap-2.5 flex-1 min-w-0 group"
            title="My profile"
          >
            <div className="w-7 h-7 rounded-full bg-[var(--color-primary)]/30 flex items-center justify-center shrink-0">
              <User size={13} className="text-[var(--color-primary)]" />
            </div>
            <span className="flex-1 text-xs font-medium text-[var(--color-text)] truncate group-hover:text-[var(--color-primary)] transition-colors">
              {username}
            </span>
          </Link>
          <NotificationBell externalOpen={notifOpen} onOpenChange={setNotifOpen} />
          <button
            onClick={() => setIsDark(v => !v)}
            className="text-[var(--color-text-muted)] hover:text-[var(--color-text)] transition-colors shrink-0"
            title={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
          >
            {isDark ? <Sun size={14} /> : <Moon size={14} />}
          </button>
          <button
            onClick={handleLogout}
            className="text-[var(--color-text-muted)] hover:text-red-400 transition-colors shrink-0"
            title="Logout"
          >
            <LogOut size={14} />
          </button>
        </div>
      </div>
    </aside>
  )
}


