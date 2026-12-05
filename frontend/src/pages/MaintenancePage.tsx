import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Wrench, Plus, Play, CheckCircle, XCircle, AlertTriangle, CalendarClock, RotateCcw, Copy } from 'lucide-react'
import {
  getServers, getMaintenanceHistory,
  scheduleMaintenance, startMaintenance, finishMaintenance, cancelMaintenance,
  getWarrantyAlerts, getUpcomingMaintenance, getVms, resumeAllVms,
} from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Link } from 'react-router-dom'
import type { MaintenanceWindow } from '@/types'

const statusColor: Record<string, string> = {
  SCHEDULED:   'info',
  IN_PROGRESS: 'warning',
  COMPLETED:   'success',
  CANCELLED:   'muted',
}

function WindowRow({ w, serverId, onAction, onDuplicate }: {
  w: MaintenanceWindow
  serverId: string
  onAction: () => void
  onDuplicate: (w: MaintenanceWindow) => void
}) {
  const qc = useQueryClient()

  const start = useMutation({
    mutationFn: () => startMaintenance(serverId, w.id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['maintenance', serverId] }); qc.invalidateQueries({ queryKey: ['servers'] }); qc.invalidateQueries({ queryKey: ['vms'] }); qc.invalidateQueries({ queryKey: ['fleet-monitor'] }); onAction() },
  })
  const finish = useMutation({
    mutationFn: () => finishMaintenance(serverId, w.id, {}),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['maintenance', serverId] }); qc.invalidateQueries({ queryKey: ['servers'] }); qc.invalidateQueries({ queryKey: ['vms'] }); qc.invalidateQueries({ queryKey: ['fleet-monitor'] }); onAction() },
  })
  const cancel = useMutation({
    mutationFn: () => cancelMaintenance(serverId, w.id),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['maintenance', serverId] }); qc.invalidateQueries({ queryKey: ['servers'] }); qc.invalidateQueries({ queryKey: ['vms'] }); qc.invalidateQueries({ queryKey: ['fleet-monitor'] }); onAction() },
  })

  return (
    <div className="flex items-start gap-4 py-4 border-b border-[var(--color-border)]/50 last:border-0">
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2 flex-wrap">
          <span className="text-sm font-medium text-[var(--color-text)]">{w.maintenanceType}</span>
          <Badge variant={statusColor[w.status] as never}>{w.status}</Badge>
          {w.externalTicketRef && <Badge variant="muted">{w.externalTicketRef}</Badge>}
        </div>
        {w.description && <p className="text-xs text-[var(--color-text-muted)] mt-1">{w.description}</p>}
        <div className="text-xs text-[var(--color-text-muted)] mt-1 space-x-3">
          <span>Scheduled: {new Date(w.scheduledStart).toLocaleString()}</span>
          {w.technicianUsername && <span>Tech: {w.technicianUsername}</span>}
        </div>
        {w.findings && <p className="text-xs text-[var(--color-text-muted)] mt-1 italic">Findings: {w.findings}</p>}
      </div>
      <div className="flex gap-2 shrink-0 items-start">
        {w.status === 'SCHEDULED' && (
          <>
            <Button size="sm" variant="secondary" onClick={() => start.mutate()} disabled={start.isPending}>
              <Play size={11} /> Start
            </Button>
            <Button size="sm" variant="ghost" onClick={() => cancel.mutate()} disabled={cancel.isPending}>
              <XCircle size={11} /> Cancel
            </Button>
          </>
        )}
        {w.status === 'IN_PROGRESS' && (
          <Button size="sm" variant="primary" onClick={() => finish.mutate()} disabled={finish.isPending}>
            <CheckCircle size={11} /> Finish
          </Button>
        )}
        <button
          onClick={() => onDuplicate(w)}
          className="text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors p-1 rounded"
          title="Duplicate as new window"
        >
          <Copy size={12} />
        </button>
      </div>
    </div>
  )
}

export default function MaintenancePage() {
  const qc = useQueryClient()
  const [serverId, setServerId] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({
    maintenanceType: 'PLANNED',
    description: '',
    scheduledStart: '',
    externalTicketRef: '',
  })

  const { data: serversPage } = useQuery({
    queryKey: ['servers', '', 0],
    queryFn: () => getServers({ size: 100 }),
  })

  const { data: warrantyAlerts } = useQuery({
    queryKey: ['warranty-alerts'],
    queryFn: getWarrantyAlerts,
    staleTime: 5 * 60_000,
  })

  const { data: upcomingWindows } = useQuery({
    queryKey: ['maintenance-upcoming'],
    queryFn: () => getUpcomingMaintenance(14),
    staleTime: 5 * 60_000,
  })

  const { data: windows, isLoading, error } = useQuery({
    queryKey: ['maintenance', serverId],
    queryFn: () => getMaintenanceHistory(serverId),
    enabled: !!serverId,
  })

  const { data: serverVms } = useQuery({
    queryKey: ['vms', { physicalServerId: serverId }],
    queryFn: () => getVms({ physicalServerId: serverId }),
    enabled: !!serverId,
  })

  const resumeAll = useMutation({
    mutationFn: () => resumeAllVms(serverId),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['vms', { physicalServerId: serverId }] })
      qc.invalidateQueries({ queryKey: ['vms'] })
    },
  })

  const schedule = useMutation({
    mutationFn: () => scheduleMaintenance(serverId, {
      ...form,
      scheduledStart: new Date(form.scheduledStart).toISOString(),
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['maintenance', serverId] })
      qc.invalidateQueries({ queryKey: ['maintenance-upcoming'] })
      qc.invalidateQueries({ queryKey: ['servers'] })
      setShowForm(false)
      setForm({ maintenanceType: 'PLANNED', description: '', scheduledStart: '', externalTicketRef: '' })
    },
  })

  const servers = serversPage?.content.filter(s =>
    ['ACTIVE', 'MAINTENANCE', 'SUSPENDED'].includes(s.status)
  ) ?? []

  const selectedServer = servers.find(s => s.id === serverId)
  const suspendedVmCount = serverVms?.content.filter(v => v.status === 'SUSPENDED').length ?? 0

  const expiredAlerts = warrantyAlerts?.filter(a => a.expired) ?? []
  const expiringSoonAlerts = warrantyAlerts?.filter(a => !a.expired && a.daysUntilExpiry <= 90) ?? []

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <h1 className="text-lg font-bold text-[var(--color-text)]">Maintenance</h1>
        <div className="flex items-center gap-2">
          {serverId && selectedServer?.status === 'ACTIVE' && suspendedVmCount > 0 && (
            <Button size="sm" variant="secondary"
              onClick={() => resumeAll.mutate()}
              disabled={resumeAll.isPending}
            >
              <RotateCcw size={13} />
              {resumeAll.isPending ? 'Resuming…' : `Resume ${suspendedVmCount} suspended VM${suspendedVmCount > 1 ? 's' : ''}`}
            </Button>
          )}
          {serverId && (
            <Button size="sm" onClick={() => setShowForm(s => !s)}>
              <Plus size={13} /> Schedule window
            </Button>
          )}
        </div>
      </div>

      {/* Warranty alerts banner */}
      {(expiredAlerts.length > 0 || expiringSoonAlerts.length > 0) && (
        <div className="space-y-2">
          {expiredAlerts.length > 0 && (
            <div className="rounded-lg border border-red-500/40 bg-red-500/10 px-4 py-3">
              <div className="flex items-center gap-2 mb-2">
                <AlertTriangle size={14} className="text-red-400" />
                <span className="text-xs font-semibold text-red-400">
                  {expiredAlerts.length} server{expiredAlerts.length > 1 ? 's' : ''} with expired warranty
                </span>
              </div>
              <div className="flex flex-wrap gap-2">
                {expiredAlerts.map(a => (
                  <Link key={a.serverId} to={`/servers/${a.serverId}`}
                    className="text-xs text-red-300 hover:text-red-200 underline underline-offset-2">
                    {a.hostname}
                    {a.warrantyExpiryDate && ` (expired ${a.warrantyExpiryDate})`}
                  </Link>
                ))}
              </div>
            </div>
          )}
          {expiringSoonAlerts.length > 0 && (
            <div className="rounded-lg border border-amber-500/40 bg-amber-500/10 px-4 py-3">
              <div className="flex items-center gap-2 mb-2">
                <AlertTriangle size={14} className="text-amber-400" />
                <span className="text-xs font-semibold text-amber-400">
                  {expiringSoonAlerts.length} server{expiringSoonAlerts.length > 1 ? 's' : ''} with warranty expiring within 90 days
                </span>
              </div>
              <div className="flex flex-wrap gap-2">
                {expiringSoonAlerts.map(a => (
                  <Link key={a.serverId} to={`/servers/${a.serverId}`}
                    className="text-xs text-amber-300 hover:text-amber-200 underline underline-offset-2">
                    {a.hostname} ({a.daysUntilExpiry}d left)
                  </Link>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {/* Upcoming maintenance across all servers */}
      {upcomingWindows && upcomingWindows.length > 0 && (
        <Card>
          <CardHeader>
            <div className="flex items-center gap-2">
              <CalendarClock size={14} className="text-[var(--color-primary)]" />
              <CardTitle>Upcoming maintenance (next 14 days)</CardTitle>
              <Badge variant="info">{upcomingWindows.length}</Badge>
            </div>
          </CardHeader>
          <div className="space-y-0">
            {upcomingWindows.map(w => (
              <div key={w.id} className="flex items-center gap-4 py-2.5 border-b border-[var(--color-border)]/50 last:border-0">
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2 text-xs">
                    <Link to={`/servers/${w.serverId}`}
                      className="font-medium text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] truncate">
                      {w.serverHostname}
                    </Link>
                    <Badge variant={statusColor[w.status] as never}>{w.status}</Badge>
                    <span className="text-[var(--color-text-muted)]">{w.maintenanceType}</span>
                  </div>
                  {w.description && (
                    <p className="text-[11px] text-[var(--color-text-muted)] mt-0.5 truncate">{w.description}</p>
                  )}
                </div>
                <span className="text-xs text-[var(--color-text-muted)] shrink-0">
                  {new Date(w.scheduledStart).toLocaleDateString()}
                </span>
              </div>
            ))}
          </div>
        </Card>
      )}

      {/* Server select */}
      <select
        className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
        value={serverId}
        onChange={e => setServerId(e.target.value)}
      >
        <option value="">Select server to view/manage its windows…</option>
        {servers.map(s => (
          <option key={s.id} value={s.id}>{s.hostname} ({s.status})</option>
        ))}
      </select>

      {/* Schedule form */}
      {showForm && serverId && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <CardTitle>Schedule maintenance window</CardTitle>
              <button
                onClick={() => setForm({ maintenanceType: 'PLANNED', description: 'Routine hardware inspection and firmware update', scheduledStart: '2027-01-15T09:00', externalTicketRef: 'TICKET-1234' })}
                className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
              >Prefill demo data</button>
            </div>
          </CardHeader>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="flex flex-col gap-1.5">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Type</label>
              <select
                className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={form.maintenanceType}
                onChange={e => setForm(f => ({ ...f, maintenanceType: e.target.value }))}
              >
                {['PLANNED', 'EMERGENCY', 'UPGRADE', 'INSPECTION'].map(t => (
                  <option key={t}>{t}</option>
                ))}
              </select>
            </div>
            <Input label="Scheduled start" type="datetime-local" value={form.scheduledStart}
              onChange={e => setForm(f => ({ ...f, scheduledStart: e.target.value }))} required />
            <Input label="Description" value={form.description}
              onChange={e => setForm(f => ({ ...f, description: e.target.value }))}
              placeholder="Routine hardware check…" />
            <Input label="Ticket reference" value={form.externalTicketRef}
              onChange={e => setForm(f => ({ ...f, externalTicketRef: e.target.value }))}
              placeholder="JIRA-1234" />
          </div>
          <div className="flex gap-2 mt-4">
            <Button size="sm" onClick={() => schedule.mutate()} disabled={!form.scheduledStart || schedule.isPending}>
              {schedule.isPending ? 'Scheduling…' : 'Schedule'}
            </Button>
            <Button size="sm" variant="ghost" onClick={() => setShowForm(false)}>Cancel</Button>
          </div>
          {schedule.isError && <p className="text-xs text-red-400 mt-2">Failed to schedule maintenance</p>}
        </Card>
      )}

      {/* Per-server windows */}
      {!serverId && !upcomingWindows?.length && (
        <div className="flex flex-col items-center justify-center h-48 text-[var(--color-text-muted)]">
          <Wrench size={40} className="mb-3 opacity-30" />
          <p className="text-sm">Select a server to view and manage its maintenance windows</p>
        </div>
      )}
      {serverId && isLoading && <PageLoader />}
      {serverId && error && <ErrorMessage message="Failed to load maintenance history" />}
      {serverId && windows && (
        <Card>
          <CardHeader>
            <CardTitle>Maintenance windows</CardTitle>
            <Badge variant="muted">{windows.length}</Badge>
          </CardHeader>
          {windows.length === 0
            ? <p className="text-xs text-[var(--color-text-muted)]">No maintenance windows scheduled</p>
            : windows.map(w => (
              <WindowRow key={w.id} w={w} serverId={serverId}
                onAction={() => qc.invalidateQueries({ queryKey: ['maintenance', serverId] })}
                onDuplicate={(win) => {
                  setForm({
                    maintenanceType: win.maintenanceType,
                    description: win.description ?? '',
                    scheduledStart: '',
                    externalTicketRef: win.externalTicketRef ?? '',
                  })
                  setShowForm(true)
                  window.scrollTo({ top: 0, behavior: 'smooth' })
                }} />
            ))
          }
        </Card>
      )}
    </div>
  )
}
