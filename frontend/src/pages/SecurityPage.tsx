import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ShieldAlert, AlertTriangle, Lock, Activity, Users, List } from 'lucide-react'
import { getSecurityAudit, getAuditEvents, getUsers } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import type { AuditEvent } from '@/types'

type Days = 7 | 30 | 90
type Tab = 'overview' | 'activity'

const ENTITY_COLORS: Record<string, string> = {
  SERVER:         'text-blue-400',
  VM:             'text-purple-400',
  USER:           'text-green-400',
  REQUEST:        'text-amber-400',
  PURCHASE_ORDER: 'text-orange-400',
  SUPPLIER:       'text-cyan-400',
  OFFER:          'text-indigo-400',
}

const ACTION_BADGE: Record<string, 'success' | 'warning' | 'danger' | 'muted' | 'default'> = {
  CREATE:               'success',
  LOGIN_SUCCESS:        'success',
  USER_ACTIVATE:        'success',
  UPDATE:               'default',
  CONTAINER_CONFIG_SET: 'default',
  STATUS_CHANGE:        'warning',
  USER_ROLE_CHANGE:     'warning',
  USER_DEACTIVATE:      'warning',
  MARK_PREFERRED:       'warning',
  LOGIN_FAILURE:        'danger',
  DECOMMISSIONED:       'danger',
  DEACTIVATE:           'danger',
  LIFECYCLE_DELETE:     'danger',
  BULK_VM_SUSPEND:      'danger',
}

function actionBadge(action: string) {
  const variant = ACTION_BADGE[action] ?? 'muted'
  const label = action.replace(/^LIFECYCLE_/, '').replace(/_/g, ' ')
  return <Badge variant={variant}>{label}</Badge>
}

function entityBadge(entityType: string | null) {
  if (!entityType) return <span className="text-[var(--color-text-muted)]">—</span>
  const color = ENTITY_COLORS[entityType] ?? 'text-[var(--color-text-muted)]'
  return <span className={`text-xs font-mono font-semibold ${color}`}>{entityType}</span>
}

function ActivityLogTable({ events }: { events: AuditEvent[] }) {
  if (events.length === 0) {
    return <p className="text-xs text-[var(--color-text-muted)] py-6 text-center">No events in this period</p>
  }
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-sm">
        <thead>
          <tr className="border-b border-[var(--color-border)]">
            {['Time', 'Entity', 'Action', 'Actor', 'IP', 'MFA', 'Details'].map(h => (
              <th key={h} className="px-4 py-2 text-left text-xs font-medium text-[var(--color-text-muted)] whitespace-nowrap">{h}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {events.map(ev => (
            <tr key={ev.id} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)]">
              <td className="px-4 py-2.5 text-xs text-[var(--color-text-muted)] whitespace-nowrap">
                {new Date(ev.occurredAt).toLocaleString()}
              </td>
              <td className="px-4 py-2.5 whitespace-nowrap">
                {entityBadge(ev.entityType)}
                {ev.entityId && (
                  <span className="ml-1.5 text-[10px] text-[var(--color-text-muted)] font-mono">
                    {ev.entityId.length > 8 ? ev.entityId.slice(0, 8) + '…' : ev.entityId}
                  </span>
                )}
              </td>
              <td className="px-4 py-2.5 whitespace-nowrap">{actionBadge(ev.action)}</td>
              <td className="px-4 py-2.5 text-xs text-[var(--color-text)]">{ev.performedBy ?? '—'}</td>
              <td className="px-4 py-2.5 font-mono text-xs text-[var(--color-text-muted)] whitespace-nowrap">{ev.ipAddress ?? '—'}</td>
              <td className="px-4 py-2.5">
                <Badge variant={ev.mfaVerified ? 'success' : 'muted'}>{ev.mfaVerified ? 'Yes' : 'No'}</Badge>
              </td>
              <td className="px-4 py-2.5 text-xs text-[var(--color-text-muted)] max-w-xs truncate">
                {ev.description ?? '—'}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

export default function SecurityPage() {
  const [days, setDays] = useState<Days>(30)
  const [tab, setTab] = useState<Tab>('overview')
  const [entityFilter, setEntityFilter] = useState('')
  const [actionFilter, setActionFilter] = useState('')
  const [eventsPage, setEventsPage] = useState(0)

  const { data: audit, isLoading, error } = useQuery({
    queryKey: ['security-audit', days],
    queryFn: () => getSecurityAudit(days),
    staleTime: 2 * 60_000,
  })

  const { data: users } = useQuery({
    queryKey: ['users'],
    queryFn: getUsers,
  })

  const { data: eventsPage0, isLoading: eventsLoading } = useQuery({
    queryKey: ['audit-events', days, entityFilter || null, actionFilter || null, eventsPage],
    queryFn: () => getAuditEvents({
      days,
      entityType: entityFilter || undefined,
      action: actionFilter || undefined,
      page: eventsPage,
      size: 50,
    }),
    enabled: tab === 'activity',
    staleTime: 60_000,
  })

  const totalUsers = users?.length ?? 0
  const mfaEnabled = users?.filter(u => u.mfaEnabled).length ?? 0
  const mfaPct = totalUsers > 0 ? Math.round((mfaEnabled / totalUsers) * 100) : 0

  const events = eventsPage0?.content ?? []
  const totalEvents = eventsPage0?.page?.totalElements ?? eventsPage0?.totalElements ?? 0
  const totalEventPages = eventsPage0?.page?.totalPages ?? eventsPage0?.totalPages ?? 1

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2.5">
          <ShieldAlert size={18} className="text-[var(--color-primary)]" />
          <div>
            <h1 className="text-lg font-bold text-[var(--color-text)]">Security Audit</h1>
            <p className="text-xs text-[var(--color-text-muted)] mt-0.5">Login activity, suspicious events and audit trail</p>
          </div>
        </div>
        <div className="flex gap-1 p-1 bg-[var(--color-surface-2)] rounded-lg">
          {([7, 30, 90] as Days[]).map(d => (
            <button
              key={d}
              onClick={() => setDays(d)}
              className={`px-3 py-1 rounded-md text-xs font-medium transition-colors ${
                days === d
                  ? 'bg-[var(--color-surface)] text-[var(--color-text)] shadow-sm'
                  : 'text-[var(--color-text-muted)] hover:text-[var(--color-text)]'
              }`}
            >
              {d}d
            </button>
          ))}
        </div>
      </div>

      {/* Tabs */}
      <div className="flex gap-1 border-b border-[var(--color-border)]">
        {([
          { id: 'overview', label: 'Security Overview', icon: ShieldAlert },
          { id: 'activity', label: 'Activity Log', icon: List },
        ] as { id: Tab; label: string; icon: React.ElementType }[]).map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            onClick={() => setTab(id)}
            className={`flex items-center gap-1.5 px-4 py-2.5 text-sm font-medium border-b-2 transition-colors -mb-px ${
              tab === id
                ? 'border-[var(--color-primary)] text-[var(--color-primary)]'
                : 'border-transparent text-[var(--color-text-muted)] hover:text-[var(--color-text)]'
            }`}
          >
            <Icon size={14} />
            {label}
          </button>
        ))}
      </div>

      {/* Overview tab */}
      {tab === 'overview' && (
        <>
          {isLoading && <PageLoader />}
          {error && <ErrorMessage message="Failed to load security audit report" />}

          {audit && (
            <>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
                {[
                  {
                    label: 'Login failures',
                    value: audit.totalLoginFailures,
                    sub: `${audit.loginFailuresLast24h} in last 24h`,
                    icon: <AlertTriangle size={16} className="text-red-400" />,
                    accent: audit.totalLoginFailures > 10 ? 'border-red-500/30' : '',
                  },
                  {
                    label: 'MFA coverage',
                    value: `${mfaPct}%`,
                    sub: `${mfaEnabled} / ${totalUsers} users`,
                    icon: <Lock size={16} className="text-green-400" />,
                    accent: mfaPct < 50 ? 'border-amber-500/30' : '',
                  },
                  {
                    label: 'Privileged ops',
                    value: audit.totalPrivilegedOps,
                    sub: `last ${days} days`,
                    icon: <Activity size={16} className="text-[var(--color-primary)]" />,
                    accent: '',
                  },
                  {
                    label: 'Suspicious events',
                    value: audit.recentSuspiciousEvents.length,
                    sub: `decommissions w/ MFA: ${audit.decommissionWithMfa}/${audit.totalDecommissionEvents}`,
                    icon: <Users size={16} className="text-amber-400" />,
                    accent: audit.recentSuspiciousEvents.length > 0 ? 'border-amber-500/30' : '',
                  },
                ].map(kpi => (
                  <Card key={kpi.label} className={kpi.accent}>
                    <div className="flex items-center gap-2 mb-2">
                      {kpi.icon}
                      <span className="text-xs text-[var(--color-text-muted)]">{kpi.label}</span>
                    </div>
                    <div className="text-2xl font-bold text-[var(--color-text)]">{kpi.value}</div>
                    <div className="text-[11px] text-[var(--color-text-muted)] mt-0.5">{kpi.sub}</div>
                  </Card>
                ))}
              </div>

              {audit.topFailureIps.length > 0 && (
                <Card>
                  <CardHeader>
                    <CardTitle>Top failure IPs</CardTitle>
                    <Badge variant="danger">{audit.topFailureIps.length}</Badge>
                  </CardHeader>
                  <div className="overflow-x-auto">
                    <table className="w-full text-sm">
                      <thead>
                        <tr className="border-b border-[var(--color-border)]">
                          <th className="px-5 py-2 text-left text-xs font-medium text-[var(--color-text-muted)]">IP address</th>
                          <th className="px-5 py-2 text-right text-xs font-medium text-[var(--color-text-muted)]">Failed attempts</th>
                        </tr>
                      </thead>
                      <tbody>
                        {audit.topFailureIps.map((row, i) => (
                          <tr key={i} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)]">
                            <td className="px-5 py-2.5 font-mono text-xs text-[var(--color-text)]">{row.ip}</td>
                            <td className="px-5 py-2.5 text-right">
                              <Badge variant={row.count >= 5 ? 'danger' : 'warning'}>{row.count}</Badge>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </Card>
              )}

              <Card>
                <CardHeader>
                  <CardTitle>Recent suspicious events</CardTitle>
                  <Badge variant={audit.recentSuspiciousEvents.length > 0 ? 'danger' : 'muted'}>
                    {audit.recentSuspiciousEvents.length}
                  </Badge>
                </CardHeader>
                {audit.recentSuspiciousEvents.length === 0 ? (
                  <p className="text-xs text-[var(--color-text-muted)] py-4 text-center">No suspicious events in this period</p>
                ) : (
                  <div className="overflow-x-auto">
                    <table className="w-full text-sm">
                      <thead>
                        <tr className="border-b border-[var(--color-border)]">
                          {['Time', 'Action', 'User', 'IP', 'MFA', 'Details'].map(h => (
                            <th key={h} className="px-4 py-2 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                          ))}
                        </tr>
                      </thead>
                      <tbody>
                        {[...audit.recentSuspiciousEvents]
                          .sort((a, b) => new Date(b.occurredAt).getTime() - new Date(a.occurredAt).getTime())
                          .map((ev, i) => (
                            <tr key={i} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)]">
                              <td className="px-4 py-2.5 text-xs text-[var(--color-text-muted)] whitespace-nowrap">
                                {new Date(ev.occurredAt).toLocaleString()}
                              </td>
                              <td className="px-4 py-2.5">
                                <Badge variant="danger">{ev.action}</Badge>
                              </td>
                              <td className="px-4 py-2.5 text-xs text-[var(--color-text)]">{ev.performedBy ?? '—'}</td>
                              <td className="px-4 py-2.5 font-mono text-xs text-[var(--color-text-muted)]">{ev.ipAddress ?? '—'}</td>
                              <td className="px-4 py-2.5">
                                <Badge variant={ev.mfaVerified ? 'success' : 'muted'}>
                                  {ev.mfaVerified ? 'Yes' : 'No'}
                                </Badge>
                              </td>
                              <td className="px-4 py-2.5 text-xs text-[var(--color-text-muted)] max-w-xs truncate">
                                {ev.description ?? (`${ev.entityType ?? ''} ${ev.entityId ?? ''}`.trim() || '—')}
                              </td>
                            </tr>
                          ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </Card>

              <p className="text-[11px] text-[var(--color-text-muted)] text-right">
                Report generated: {new Date(audit.generatedAt).toLocaleString()} ·
                Period: {new Date(audit.from).toLocaleDateString()} – {new Date(audit.to).toLocaleDateString()}
              </p>
            </>
          )}
        </>
      )}

      {/* Activity Log tab */}
      {tab === 'activity' && (
        <div className="space-y-4">
          {/* Filters */}
          <div className="flex flex-wrap gap-3 items-center">
            <select
              value={entityFilter}
              onChange={e => { setEntityFilter(e.target.value); setEventsPage(0) }}
              className="text-xs px-3 py-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-[var(--color-text)] focus:outline-none"
            >
              <option value="">All entity types</option>
              {['SERVER', 'VM', 'USER', 'REQUEST', 'PURCHASE_ORDER', 'SUPPLIER', 'OFFER'].map(et => (
                <option key={et} value={et}>{et}</option>
              ))}
            </select>
            <select
              value={actionFilter}
              onChange={e => { setActionFilter(e.target.value); setEventsPage(0) }}
              className="text-xs px-3 py-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-[var(--color-text)] focus:outline-none"
            >
              <option value="">All actions</option>
              {[
                'CREATE', 'UPDATE', 'STATUS_CHANGE',
                'LOGIN_SUCCESS', 'LOGIN_FAILURE',
                'USER_CREATE', 'USER_ROLE_CHANGE', 'USER_ACTIVATE', 'USER_DEACTIVATE',
                'LIFECYCLE_START', 'LIFECYCLE_SUSPEND', 'LIFECYCLE_RESUME', 'LIFECYCLE_DELETE',
                'BULK_VM_SUSPEND', 'CONTAINER_CONFIG_SET',
                'DECOMMISSIONED', 'PDF_GENERATED',
              ].map(a => (
                <option key={a} value={a}>{a.replace(/_/g, ' ')}</option>
              ))}
            </select>
            {(entityFilter || actionFilter) && (
              <button
                onClick={() => { setEntityFilter(''); setActionFilter(''); setEventsPage(0) }}
                className="text-xs text-[var(--color-text-muted)] hover:text-[var(--color-text)] underline"
              >
                Clear filters
              </button>
            )}
            <span className="ml-auto text-xs text-[var(--color-text-muted)]">
              {totalEvents} event{totalEvents !== 1 ? 's' : ''} in last {days}d
            </span>
          </div>

          <Card>
            {eventsLoading ? (
              <PageLoader />
            ) : (
              <ActivityLogTable events={events} />
            )}
          </Card>

          {/* Pagination */}
          {totalEventPages > 1 && (
            <div className="flex items-center justify-center gap-2">
              <button
                disabled={eventsPage === 0}
                onClick={() => setEventsPage(p => p - 1)}
                className="px-3 py-1.5 text-xs rounded-lg border border-[var(--color-border)] disabled:opacity-40 hover:bg-[var(--color-surface-2)] transition-colors"
              >
                Previous
              </button>
              <span className="text-xs text-[var(--color-text-muted)]">
                Page {eventsPage + 1} of {totalEventPages}
              </span>
              <button
                disabled={eventsPage >= totalEventPages - 1}
                onClick={() => setEventsPage(p => p + 1)}
                className="px-3 py-1.5 text-xs rounded-lg border border-[var(--color-border)] disabled:opacity-40 hover:bg-[var(--color-surface-2)] transition-colors"
              >
                Next
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
