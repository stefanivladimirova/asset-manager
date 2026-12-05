import { useState, useEffect } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import {
  Cpu, Plus, Search, ChevronDown, ChevronUp, Play, Pause,
  RotateCcw, Trash2, Shield, UserPlus, AlertTriangle, Download,
  Activity, History, Container,
} from 'lucide-react'
import {
  getVms, getServers, getUsers, createVm, vmLifecycle,
  getVmAccess, grantVmAccess, revokeVmAccess,
  getVmMetrics, getVmLifecycleHistory, getContainerConfig, setContainerConfig,
  getRequest, getAllVms, importVms,
} from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { ExportButton } from '@/components/ui/ExportButton'
import { ImportModal } from '@/components/ui/ImportModal'
import { exportJson, exportCsv } from '@/lib/exportUtils'
import type { VmDto, VmStatus, VmType, VmAccessGrant, Page, ResourceRequest } from '@/types'

// Spring Boot 3.x nests pagination under "page"; helper reads either format
function pageTotal<T>(p?: Page<T>): number {
  return p?.page?.totalElements ?? p?.totalElements ?? p?.content?.length ?? 0
}
function pageTotalPages<T>(p?: Page<T>): number {
  return p?.page?.totalPages ?? p?.totalPages ?? 1
}
function pageNumber<T>(p?: Page<T>): number {
  return p?.page?.number ?? p?.number ?? 0
}

// -----------------------------------------------------------------------
// Helpers
// -----------------------------------------------------------------------

const STATUS_COLORS: Record<VmStatus, string> = {
  CREATING:  'bg-yellow-500/15 text-yellow-400 border-yellow-500/30',
  ACTIVE:    'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
  SUSPENDED: 'bg-orange-500/15 text-orange-400 border-orange-500/30',
  DELETED:   'bg-red-500/15 text-red-400 border-red-500/30',
}

const TYPE_COLORS: Record<VmType, string> = {
  VM:               'bg-blue-500/15 text-blue-400 border-blue-500/30',
  DOCKER_CONTAINER: 'bg-cyan-500/15 text-cyan-400 border-cyan-500/30',
}

function VmStatusBadge({ status }: { status: VmStatus }) {
  return (
    <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium border ${STATUS_COLORS[status]}`}>
      {status}
    </span>
  )
}

function VmTypeBadge({ type }: { type: VmType }) {
  return (
    <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium border ${TYPE_COLORS[type]}`}>
      {type === 'DOCKER_CONTAINER' ? 'Docker' : 'VM'}
    </span>
  )
}

// -----------------------------------------------------------------------
// Overprovisioning indicator (shown in create form)
// -----------------------------------------------------------------------

function CapacityBar({ label, used, total, adding }: {
  label: string; used: number; total: number; adding: number
}) {
  if (!total) return null
  const usedPct   = Math.min((used / total) * 100, 100)
  const addingPct = Math.min((adding / total) * 100, 100)
  const over      = used + adding > total
  return (
    <div className="space-y-1">
      <div className="flex justify-between text-xs text-[var(--color-text-muted)]">
        <span>{label}</span>
        <span className={over ? 'text-red-400 font-medium' : ''}>
          {used + adding} / {total} {over ? '⚠ over' : ''}
        </span>
      </div>
      <div className="h-2 rounded-full bg-[var(--color-surface-2)] overflow-hidden relative">
        <div className="absolute inset-y-0 left-0 rounded-full bg-[var(--color-primary)]/60"
             style={{ width: `${usedPct}%` }} />
        <div className={`absolute inset-y-0 rounded-full transition-all ${over ? 'bg-red-500' : 'bg-[var(--color-primary)]'}`}
             style={{ left: `${usedPct}%`, width: `${Math.min(addingPct, 100 - usedPct)}%` }} />
      </div>
    </div>
  )
}

// -----------------------------------------------------------------------
// Create VM form
// -----------------------------------------------------------------------

const EMPTY = {
  physicalServerId: '', name: '', type: 'VM' as VmType,
  vcpuCount: '', ramGb: '', diskGb: '', vgpuCount: '',
  assignedUserId: '', assignedProject: '',
  periodStart: '', periodEnd: '', osImage: '', notes: '',
}

function CreateVmForm({ onClose, prefill }: { onClose: () => void; prefill?: ResourceRequest }) {
  const qc = useQueryClient()
  const [form, setForm] = useState(EMPTY)

  useEffect(() => {
    if (!prefill) return
    setForm(prev => ({
      ...prev,
      vcpuCount:       prefill.requiredCpu    != null ? String(prefill.requiredCpu)    : prev.vcpuCount,
      ramGb:           prefill.requiredRamGb  != null ? String(prefill.requiredRamGb)  : prev.ramGb,
      diskGb:          prefill.requiredDiskGb != null ? String(prefill.requiredDiskGb) : prev.diskGb,
      periodStart:     prefill.periodStart ?? prev.periodStart,
      periodEnd:       prefill.periodEnd   ?? prev.periodEnd,
      assignedProject: prefill.department  ?? prev.assignedProject,
      notes:           prefill.purpose     ?? prev.notes,
    }))
  }, [prefill])

  const { data: serversPage } = useQuery({
    queryKey: ['servers', '', 0],
    queryFn: () => getServers({ size: 100 }),
  })
  const { data: users } = useQuery({
    queryKey: ['users'],
    queryFn: getUsers,
  })

  // Load current VM totals for chosen server to show capacity
  const { data: serverVms } = useQuery({
    queryKey: ['vms', form.physicalServerId, ''],
    queryFn: () => getVms({ physicalServerId: form.physicalServerId }),
    enabled: !!form.physicalServerId,
  })

  const activeServers = serversPage?.content.filter(s => s.status === 'ACTIVE') ?? []
  const chosenServer  = activeServers.find(s => s.id === form.physicalServerId)

  // Sum already-allocated resources on this server
  const allocatedVcpu = serverVms?.content
    .filter(v => v.status !== 'DELETED')
    .reduce((s, v) => s + Number(v.vcpuCount), 0) ?? 0
  const allocatedRam = serverVms?.content
    .filter(v => v.status !== 'DELETED')
    .reduce((s, v) => s + Number(v.ramGb), 0) ?? 0
  const allocatedDisk = serverVms?.content
    .filter(v => v.status !== 'DELETED')
    .reduce((s, v) => s + Number(v.diskGb), 0) ?? 0

  const f = (k: keyof typeof EMPTY) => ({
    value: form[k] as string,
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>) =>
      setForm(p => ({ ...p, [k]: e.target.value })),
  })

  const create = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = {
        physicalServerId: form.physicalServerId,
        name: form.name,
        type: form.type,
        vcpuCount: parseFloat(form.vcpuCount),
        ramGb: parseFloat(form.ramGb),
        diskGb: parseFloat(form.diskGb),
      }
      if (form.vgpuCount)       payload.vgpuCount       = parseFloat(form.vgpuCount)
      if (form.assignedUserId)  payload.assignedUserId  = form.assignedUserId
      if (form.assignedProject) payload.assignedProject = form.assignedProject
      if (form.periodStart)     payload.periodStart     = form.periodStart
      if (form.periodEnd)       payload.periodEnd       = form.periodEnd
      if (form.osImage)         payload.osImage         = form.osImage
      if (form.notes)           payload.notes           = form.notes
      if (prefill?.id)          payload.resourceRequestId = prefill.id
      return createVm(payload)
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['vms'] })
      qc.invalidateQueries({ queryKey: ['requests'] })
      qc.invalidateQueries({ queryKey: ['requests-mine'] })
      onClose()
    },
  })

  const addingVcpu = parseFloat(form.vcpuCount) || 0
  const addingRam  = parseFloat(form.ramGb) || 0
  const addingDisk = parseFloat(form.diskGb) || 0
  const isOverprov = chosenServer ? (
    (chosenServer.cpuCores != null && allocatedVcpu + addingVcpu > chosenServer.cpuCores) ||
    (chosenServer.ramGb    != null && allocatedRam  + addingRam  > chosenServer.ramGb)    ||
    (chosenServer.totalDiskGb != null && allocatedDisk + addingDisk > chosenServer.totalDiskGb)
  ) : false

  const canSubmit = form.physicalServerId && form.name.trim() &&
    form.vcpuCount && form.ramGb && form.diskGb && !create.isPending

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Cpu size={16} className="text-[var(--color-primary)]" />
            <CardTitle>Create Virtual Machine</CardTitle>
          </div>
          {!prefill && (
            <button
              onClick={() => setForm(prev => ({
                ...prev,
                name: `vm-demo-${String(Math.floor(Math.random() * 90) + 10)}`,
                type: 'VM' as VmType,
                vcpuCount: '8', ramGb: '32', diskGb: '200',
                osImage: 'Ubuntu 24.04 LTS',
                assignedProject: 'Demo Project',
                periodStart: '2027-01-01', periodEnd: '2027-12-31',
                notes: 'Demo VM for testing purposes.',
              }))}
              className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
            >
              Prefill demo data
            </button>
          )}
        </div>
        <p className="text-xs text-[var(--color-text-muted)] mt-1">
          VM starts in <strong>CREATING</strong> status — use the <em>Start</em> action to activate it.
        </p>
      </CardHeader>

      {prefill && (
        <div className="mt-3 px-3 py-2 rounded-lg bg-[var(--color-primary)]/10 border border-[var(--color-primary)]/30 text-xs text-[var(--color-primary)]">
          Pre-filled from approved request: <strong>{prefill.purpose}</strong>
          {prefill.department && <> · {prefill.department}</>}
        </div>
      )}

      <div className="space-y-5 mt-2">
        {/* Server */}
        <div>
          <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">
            Physical server <span className="text-red-400">*</span>
          </label>
          <select
            className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
            value={form.physicalServerId}
            onChange={e => setForm(p => ({ ...p, physicalServerId: e.target.value }))}
          >
            <option value="">— select an ACTIVE server —</option>
            {activeServers.map(s => (
              <option key={s.id} value={s.id}>{s.hostname}</option>
            ))}
          </select>
        </div>

        {/* Capacity bars */}
        {chosenServer && (
          <div className="p-3 rounded-lg bg-[var(--color-surface-2)] space-y-2">
            <p className="text-xs font-medium text-[var(--color-text-muted)] mb-2">
              Server capacity — {chosenServer.hostname}
            </p>
            <CapacityBar
              label="vCPU"
              used={allocatedVcpu}
              total={chosenServer.cpuCores ?? 0}
              adding={addingVcpu}
            />
            <CapacityBar
              label="RAM (GB)"
              used={allocatedRam}
              total={chosenServer.ramGb ?? 0}
              adding={addingRam}
            />
            <CapacityBar
              label="Disk (GB)"
              used={allocatedDisk}
              total={chosenServer.totalDiskGb ?? 0}
              adding={addingDisk}
            />
          </div>
        )}

        {isOverprov && (
          <div className="flex items-center gap-2 p-3 rounded-lg bg-orange-500/10 border border-orange-500/30">
            <AlertTriangle size={14} className="text-orange-400 shrink-0" />
            <p className="text-xs text-orange-400">
              Overprovisioning warning — the total allocated resources will exceed the physical server capacity. Proceed only if intentional.
            </p>
          </div>
        )}

        {/* Identity */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Input label="Name *" placeholder="web-app-01" {...f('name')} />
          <div>
            <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Type</label>
            <select
              className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
              value={form.type}
              onChange={e => setForm(p => ({ ...p, type: e.target.value as VmType }))}
            >
              <option value="VM">Virtual Machine (VM)</option>
              <option value="DOCKER_CONTAINER">Docker Container</option>
            </select>
          </div>
        </div>

        {/* Resources */}
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <Input label="vCPU *" type="number" placeholder="4" {...f('vcpuCount')} />
          <Input label="RAM (GB) *" type="number" placeholder="16" {...f('ramGb')} />
          <Input label="Disk (GB) *" type="number" placeholder="200" {...f('diskGb')} />
          <Input label="vGPU" type="number" placeholder="0" {...f('vgpuCount')} />
        </div>

        {/* Assignment */}
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Assigned user</label>
            <select
              className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
              value={form.assignedUserId}
              onChange={e => setForm(p => ({ ...p, assignedUserId: e.target.value }))}
            >
              <option value="">— none —</option>
              {users?.map(u => (
                <option key={u.id} value={u.id}>{u.username}{u.fullName ? ` (${u.fullName})` : ''}</option>
              ))}
            </select>
          </div>
          <Input label="Project" placeholder="WebApp, ML Platform…" {...f('assignedProject')} />
        </div>

        {/* Period + OS */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <Input label="Period start" type="date" {...f('periodStart')} />
          <Input label="Period end" type="date" {...f('periodEnd')} />
          <Input label="OS / Image" placeholder="Ubuntu 22.04" {...f('osImage')} />
        </div>

        {/* Purpose */}
        <div>
          <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Purpose</label>
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-sm text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={2}
            placeholder="Reason for this allocation…"
            {...f('notes')}
          />
        </div>
      </div>

      <div className="flex gap-2 mt-5 pt-4 border-t border-[var(--color-border)]/50">
        <Button onClick={() => create.mutate()} disabled={!canSubmit}>
          {create.isPending ? 'Creating…' : 'Create VM'}
        </Button>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
      </div>
      {create.isError && (
        <p className="text-xs text-red-400 mt-2">
          {(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to create VM'}
        </p>
      )}
    </Card>
  )
}

// -----------------------------------------------------------------------
// Access grants panel
// -----------------------------------------------------------------------

function AccessPanel({ vmId }: { vmId: string }) {
  const qc = useQueryClient()
  const [userId, setUserId] = useState('')
  const [role, setRole]     = useState('VIEWER')

  const { data: grants, isLoading } = useQuery({
    queryKey: ['vm-access', vmId],
    queryFn: () => getVmAccess(vmId),
  })
  const { data: users } = useQuery({ queryKey: ['users'], queryFn: getUsers })

  const grant = useMutation({
    mutationFn: () => grantVmAccess(vmId, userId, role),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['vm-access', vmId] }); setUserId('') },
  })
  const revoke = useMutation({
    mutationFn: (uid: string) => revokeVmAccess(vmId, uid),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['vm-access', vmId] }),
  })

  const ROLE_COLORS: Record<string, string> = {
    OWNER:    'text-purple-400',
    OPERATOR: 'text-blue-400',
    VIEWER:   'text-slate-400',
  }

  return (
    <div className="space-y-3">
      <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider">
        Access Grants
      </p>

      {isLoading ? (
        <p className="text-xs text-[var(--color-text-muted)]">Loading…</p>
      ) : grants?.length === 0 ? (
        <p className="text-xs text-[var(--color-text-muted)]">No access grants yet.</p>
      ) : (
        <div className="space-y-1">
          {grants?.map((g: VmAccessGrant) => (
            <div key={g.id} className="flex items-center justify-between py-1 px-2 rounded bg-[var(--color-surface-2)]">
              <div className="flex items-center gap-2">
                <Shield size={12} className="text-[var(--color-text-muted)]" />
                <span className="text-xs text-[var(--color-text)]">{g.username}</span>
                <span className={`text-xs font-medium ${ROLE_COLORS[g.accessRole] ?? 'text-slate-400'}`}>
                  {g.accessRole}
                </span>
              </div>
              <button
                onClick={() => revoke.mutate(g.userId)}
                className="text-xs text-red-400 hover:text-red-300 transition-colors"
              >
                Revoke
              </button>
            </div>
          ))}
        </div>
      )}

      {/* Grant form */}
      <div className="flex gap-2 items-end">
        <div className="flex-1">
          <select
            className="w-full px-2 py-1.5 rounded border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
            value={userId}
            onChange={e => setUserId(e.target.value)}
          >
            <option value="">— select user —</option>
            {users?.filter(u => !grants?.some(g => g.userId === u.id))
              .map(u => <option key={u.id} value={u.id}>{u.username}</option>)}
          </select>
        </div>
        <select
          className="px-2 py-1.5 rounded border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
          value={role}
          onChange={e => setRole(e.target.value)}
        >
          <option value="VIEWER">Viewer</option>
          <option value="OPERATOR">Operator</option>
          <option value="OWNER">Owner</option>
        </select>
        <Button size="sm" onClick={() => grant.mutate()} disabled={!userId || grant.isPending}>
          <UserPlus size={12} /> Grant
        </Button>
      </div>
      {grant.isError && (
        <p className="text-xs text-red-400 mt-1">
          {(grant.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Grant failed'}
        </p>
      )}
      {revoke.isError && (
        <p className="text-xs text-red-400 mt-1">
          {(revoke.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Revoke failed'}
        </p>
      )}
    </div>
  )
}

// -----------------------------------------------------------------------
// Docker compose export
// -----------------------------------------------------------------------

function exportDockerCompose(vm: VmDto) {
  const name = vm.name.replace(/[^a-z0-9_-]/gi, '_').toLowerCase()
  const yaml = `# docker-compose.yml generated by AssetManager
# VM: ${vm.name}  |  Server: ${vm.physicalServerHostname}
version: '3.9'

services:
  ${name}:
    image: ${vm.osImage ?? 'ubuntu:22.04'}
    container_name: ${name}
    restart: unless-stopped
    deploy:
      resources:
        limits:
          cpus: '${vm.vcpuCount}'
          memory: ${Math.round(Number(vm.ramGb))}G
    volumes:
      - ${name}_data:/data
    labels:
      - "assetmanager.vm.id=${vm.id}"
      - "assetmanager.project=${vm.assignedProject ?? ''}"

volumes:
  ${name}_data:
`
  const blob = new Blob([yaml], { type: 'text/yaml' })
  const url  = URL.createObjectURL(blob)
  const a    = document.createElement('a')
  a.href = url; a.download = `${name}-compose.yml`; a.click()
  URL.revokeObjectURL(url)
}

// -----------------------------------------------------------------------
// VM row (expandable)
// -----------------------------------------------------------------------

function VmRow({ vm }: { vm: VmDto }) {
  const qc = useQueryClient()
  const [open, setOpen] = useState(false)

  const lifecycle = useMutation({
    mutationFn: (action: string) => vmLifecycle(vm.id, action),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['vms'] }),
  })

  const metricsQ = useQuery({
    queryKey: ['vm-metrics', vm.id],
    queryFn: () => getVmMetrics(vm.id, 10),
    enabled: open,
  })

  const historyQ = useQuery({
    queryKey: ['vm-lifecycle', vm.id],
    queryFn: () => getVmLifecycleHistory(vm.id),
    enabled: open,
  })

  const configQ = useQuery({
    queryKey: ['vm-container-config', vm.id],
    queryFn: () => getContainerConfig(vm.id),
    enabled: open && vm.type === 'DOCKER_CONTAINER',
  })

  const [editConfig, setEditConfig] = useState(false)
  const [configForm, setConfigForm] = useState({
    imageName: '', imageTag: '', portMappings: '', envVars: '',
    volumes: '', restartPolicy: '', networkMode: '', resourceLimits: '',
  })
  const saveConfig = useMutation({
    mutationFn: () => setContainerConfig(vm.id, configForm),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['vm-container-config', vm.id] }); setEditConfig(false) },
  })

  const availableActions: { action: string; label: string; icon: React.ReactNode; danger?: boolean }[] = []
  if (vm.status === 'CREATING')  availableActions.push({ action: 'START',   label: 'Start',   icon: <Play   size={12} /> })
  if (vm.status === 'ACTIVE')    availableActions.push({ action: 'SUSPEND', label: 'Suspend', icon: <Pause  size={12} /> })
  if (vm.status === 'SUSPENDED') availableActions.push({ action: 'RESUME',  label: 'Resume',  icon: <RotateCcw size={12} /> })
  if (vm.status !== 'DELETED')   availableActions.push({ action: 'DELETE',  label: 'Delete',  icon: <Trash2 size={12} />, danger: true })

  return (
    <>
      <tr
        className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)] transition-colors cursor-pointer"
        onClick={() => setOpen(o => !o)}
      >
        <td className="px-4 py-3">
          <div className="flex items-center gap-2">
            {open ? <ChevronUp size={13} className="text-[var(--color-text-muted)]" /> : <ChevronDown size={13} className="text-[var(--color-text-muted)]" />}
            <span className="text-sm font-medium text-[var(--color-text)]">{vm.name}</span>
          </div>
        </td>
        <td className="px-4 py-3"><VmTypeBadge type={vm.type} /></td>
        <td className="px-4 py-3"><VmStatusBadge status={vm.status} /></td>
        <td className="px-4 py-3 text-xs text-[var(--color-text-muted)]">{vm.physicalServerHostname}</td>
        <td className="px-4 py-3 text-xs text-[var(--color-text-muted)]">
          {vm.vcpuCount} vCPU / {vm.ramGb} GB RAM / {vm.diskGb} GB disk
        </td>
        <td className="px-4 py-3 text-xs text-[var(--color-text-muted)]">
          {vm.assignedProject ?? vm.assignedUsername ?? '—'}
        </td>
        <td className="px-4 py-3 text-xs text-[var(--color-text-muted)]">
          {vm.periodStart
            ? <>{vm.periodStart}{vm.periodEnd ? ` → ${vm.periodEnd}` : ' → no end date'}</>
            : '—'}
        </td>
      </tr>

      {open && (
        <tr className="border-b border-[var(--color-border)]/50 bg-[var(--color-surface-2)]/50">
          <td colSpan={7} className="px-6 py-4">
            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">

              {/* Details */}
              <div className="space-y-2">
                <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider">Details</p>
                <dl className="space-y-1 text-xs">
                  {vm.osImage    && <div className="flex gap-2"><dt className="text-[var(--color-text-muted)] w-20">OS / Image</dt><dd className="text-[var(--color-text)]">{vm.osImage}</dd></div>}
                  {vm.assignedUsername && <div className="flex gap-2"><dt className="text-[var(--color-text-muted)] w-20">User</dt><dd className="text-[var(--color-text)]">{vm.assignedUsername}</dd></div>}
                  {vm.assignedProject  && <div className="flex gap-2"><dt className="text-[var(--color-text-muted)] w-20">Project</dt><dd className="text-[var(--color-text)]">{vm.assignedProject}</dd></div>}
                  {vm.notes      && <div className="flex gap-2"><dt className="text-[var(--color-text-muted)] w-20">Purpose</dt><dd className="text-[var(--color-text)]">{vm.notes}</dd></div>}
                </dl>
              </div>

              {/* Lifecycle */}
              <div className="space-y-3">
                <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider">Lifecycle</p>
                <div className="flex flex-wrap gap-2">
                  {availableActions.map(a => (
                    <Button
                      key={a.action}
                      size="sm"
                      variant={a.danger ? 'danger' : 'secondary'}
                      onClick={e => { e.stopPropagation(); lifecycle.mutate(a.action) }}
                      disabled={lifecycle.isPending}
                    >
                      {a.icon} {a.label}
                    </Button>
                  ))}
                  {vm.type === 'DOCKER_CONTAINER' && (
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={e => { e.stopPropagation(); exportDockerCompose(vm) }}
                    >
                      <Download size={12} /> docker-compose.yml
                    </Button>
                  )}
                </div>
                {lifecycle.isError && (
                  <p className="text-xs text-red-400">
                    {(lifecycle.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Action failed'}
                  </p>
                )}
              </div>

              {/* Access grants */}
              <div onClick={e => e.stopPropagation()}>
                <AccessPanel vmId={vm.id} />
              </div>
            </div>

            {/* Second row: Metrics, Lifecycle history, Docker Config */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-6 mt-4 pt-4 border-t border-[var(--color-border)]/40">

              {/* Metrics history */}
              <div className="space-y-2">
                <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider flex items-center gap-1">
                  <Activity size={11} /> Metrics (last 10)
                </p>
                {metricsQ.isLoading && <p className="text-xs text-[var(--color-text-muted)]">Loading…</p>}
                {metricsQ.data && metricsQ.data.length === 0 && (
                  <p className="text-xs text-[var(--color-text-muted)]">No metrics recorded</p>
                )}
                {metricsQ.data && metricsQ.data.length > 0 && (
                  <table className="w-full text-xs">
                    <thead>
                      <tr className="text-[var(--color-text-muted)]">
                        <th className="text-left pb-1">CPU%</th>
                        <th className="text-left pb-1">RAM%</th>
                        <th className="text-left pb-1">Disk%</th>
                        <th className="text-left pb-1">When</th>
                      </tr>
                    </thead>
                    <tbody>
                      {metricsQ.data.map(m => (
                        <tr key={m.id} className="border-t border-[var(--color-border)]/30">
                          <td className="py-0.5 text-[var(--color-text)]">{m.cpuUsagePct?.toFixed(1) ?? '—'}</td>
                          <td className="py-0.5 text-[var(--color-text)]">{m.ramUsagePct?.toFixed(1) ?? '—'}</td>
                          <td className="py-0.5 text-[var(--color-text)]">{m.diskUsagePct?.toFixed(1) ?? '—'}</td>
                          <td className="py-0.5 text-[var(--color-text-muted)]">{new Date(m.recordedAt).toLocaleDateString()}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                )}
              </div>

              {/* Lifecycle transition history */}
              <div className="space-y-2">
                <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider flex items-center gap-1">
                  <History size={11} /> Lifecycle History
                </p>
                {historyQ.isLoading && <p className="text-xs text-[var(--color-text-muted)]">Loading…</p>}
                {historyQ.data && historyQ.data.length === 0 && (
                  <p className="text-xs text-[var(--color-text-muted)]">No transitions recorded</p>
                )}
                {historyQ.data && historyQ.data.length > 0 && (
                  <div className="space-y-1 max-h-32 overflow-y-auto">
                    {historyQ.data.map(h => (
                      <div key={h.id} className="text-xs flex gap-2 items-start">
                        <span className="text-[var(--color-text-muted)] shrink-0">{new Date(h.createdAt).toLocaleDateString()}</span>
                        <span className="text-[var(--color-text)]">
                          {h.fromStatus ?? '—'} → {h.toStatus}
                          {h.triggeredBy && <span className="text-[var(--color-text-muted)]"> by {h.triggeredBy}</span>}
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Docker Container Config */}
              {vm.type === 'DOCKER_CONTAINER' && (
                <div className="space-y-2" onClick={e => e.stopPropagation()}>
                  <p className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider flex items-center gap-1">
                    <Container size={11} /> Container Config
                  </p>
                  {!editConfig && configQ.data && (
                    <div className="space-y-1 text-xs">
                      {[
                        ['Image', configQ.data.imageName ? `${configQ.data.imageName}:${configQ.data.imageTag ?? 'latest'}` : '—'],
                        ['Ports', configQ.data.portMappings ?? '—'],
                        ['Restart', configQ.data.restartPolicy ?? '—'],
                        ['Network', configQ.data.networkMode ?? '—'],
                      ].map(([k, v]) => (
                        <div key={k} className="flex gap-2">
                          <span className="text-[var(--color-text-muted)] w-16 shrink-0">{k}</span>
                          <span className="text-[var(--color-text)] font-mono break-all">{v}</span>
                        </div>
                      ))}
                      <Button size="sm" variant="secondary" className="mt-2"
                        onClick={() => {
                          const c = configQ.data!
                          setConfigForm({
                            imageName: c.imageName ?? '', imageTag: c.imageTag ?? '',
                            portMappings: c.portMappings ?? '', envVars: c.envVars ?? '',
                            volumes: c.volumes ?? '', restartPolicy: c.restartPolicy ?? '',
                            networkMode: c.networkMode ?? '', resourceLimits: c.resourceLimits ?? '',
                          })
                          setEditConfig(true)
                        }}>
                        Edit
                      </Button>
                    </div>
                  )}
                  {!editConfig && !configQ.data && !configQ.isLoading && (
                    <Button size="sm" variant="secondary"
                      onClick={() => setEditConfig(true)}>
                      Set config
                    </Button>
                  )}
                  {editConfig && (
                    <div className="space-y-2 text-xs">
                      {(['imageName', 'imageTag', 'portMappings', 'envVars', 'volumes', 'restartPolicy', 'networkMode', 'resourceLimits'] as const).map(k => (
                        <div key={k}>
                          <label className="text-[var(--color-text-muted)] capitalize">{k}</label>
                          <input
                            className="mt-0.5 w-full px-2 py-1 rounded border border-[var(--color-border)] bg-[var(--color-surface)] text-[var(--color-text)] text-xs font-mono outline-none focus:border-[var(--color-primary)]"
                            value={configForm[k]}
                            onChange={e => setConfigForm(f => ({ ...f, [k]: e.target.value }))}
                          />
                        </div>
                      ))}
                      <div className="flex gap-2 mt-2">
                        <Button size="sm" onClick={() => saveConfig.mutate()} disabled={saveConfig.isPending}>Save</Button>
                        <Button size="sm" variant="secondary" onClick={() => setEditConfig(false)}>Cancel</Button>
                      </div>
                      {saveConfig.isError && <p className="text-red-400">Save failed</p>}
                    </div>
                  )}
                </div>
              )}

            </div>
          </td>
        </tr>
      )}
    </>
  )
}

// -----------------------------------------------------------------------
// Main page
// -----------------------------------------------------------------------

const STATUS_OPTIONS: (VmStatus | '')[] = ['', 'CREATING', 'ACTIVE', 'SUSPENDED', 'DELETED']

export default function VmsPage() {
  const qc = useQueryClient()
  const [searchParams] = useSearchParams()
  const fromRequestId = searchParams.get('fromRequest')

  const [serverFilter, setServerFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState<string>('')
  const [search, setSearch]             = useState('')
  const [page, setPage]                 = useState(0)
  const [showCreate, setShowCreate]     = useState(!!fromRequestId)
  const [showImport, setShowImport]     = useState(false)
  const [exportLoading, setExportLoading] = useState(false)

  const { data: fromRequest } = useQuery({
    queryKey: ['request', fromRequestId],
    queryFn: () => getRequest(fromRequestId!),
    enabled: !!fromRequestId,
  })

  const { data, isLoading, error } = useQuery({
    queryKey: ['vms', serverFilter, statusFilter, page],
    queryFn: () => getVms({
      physicalServerId: serverFilter || undefined,
      status: statusFilter || undefined,
    }),
  })

  const { data: serversPage } = useQuery({
    queryKey: ['servers', '', 0],
    queryFn: () => getServers({ size: 100 }),
  })
  const activeServers = serversPage?.content.filter(s => s.status === 'ACTIVE') ?? []

  const filtered = data?.content.filter(v =>
    !search ||
    v.name.toLowerCase().includes(search.toLowerCase()) ||
    (v.assignedProject?.toLowerCase().includes(search.toLowerCase())) ||
    (v.physicalServerHostname.toLowerCase().includes(search.toLowerCase()))
  ) ?? []

  if (isLoading) return <PageLoader />
  if (error)     return <ErrorMessage message="Failed to load virtual machines" />

  // Stats strip
  const all = data?.content ?? []
  const counts = {
    total:     all.length,
    active:    all.filter(v => v.status === 'ACTIVE').length,
    suspended: all.filter(v => v.status === 'SUSPENDED').length,
    creating:  all.filter(v => v.status === 'CREATING').length,
  }

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">Virtual Machines</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {pageTotal(data)} total · {counts.active} active · {counts.suspended} suspended
          </p>
        </div>
        <div className="flex items-center gap-2">
          <ExportButton
            loading={exportLoading}
            onExportJson={async () => {
              setExportLoading(true)
              const all = await getAllVms(); setExportLoading(false)
              exportJson('vms.json', all)
            }}
            onExportCsv={async () => {
              setExportLoading(true)
              const all = await getAllVms(); setExportLoading(false)
              exportCsv('vms.csv',
                ['name','type','status','physicalServerHostname','vcpuCount','ramGb','diskGb','assignedProject','assignedUsername','periodStart','periodEnd'],
                all.map(v => [v.name, v.type, v.status, v.physicalServerHostname, v.vcpuCount, v.ramGb, v.diskGb, v.assignedProject ?? '', v.assignedUsername ?? '', v.periodStart ?? '', v.periodEnd ?? ''])
              )
            }}
          />
          <Button size="sm" onClick={() => setShowImport(true)} variant="secondary">Import</Button>
          <Button size="sm" onClick={() => setShowCreate(s => !s)}>
            <Plus size={13} /> Create VM
          </Button>
        </div>
      </div>

      {/* Quick stat strip */}
      <div className="grid grid-cols-4 gap-3">
        {[
          { label: 'Total', value: pageTotal(data), color: 'text-[var(--color-text)]' },
          { label: 'Active',    value: counts.active,    color: 'text-emerald-400' },
          { label: 'Suspended', value: counts.suspended, color: 'text-orange-400' },
          { label: 'Creating',  value: counts.creating,  color: 'text-yellow-400' },
        ].map(s => (
          <Card key={s.label} padding="sm">
            <p className={`text-xl font-bold ${s.color}`}>{s.value}</p>
            <p className="text-xs text-[var(--color-text-muted)]">{s.label}</p>
          </Card>
        ))}
      </div>

      {/* Create form */}
      {showCreate && <CreateVmForm onClose={() => setShowCreate(false)} prefill={fromRequest} />}

      <ImportModal
        open={showImport}
        onClose={() => setShowImport(false)}
        onImport={async (file) => {
          const result = await importVms(file)
          qc.invalidateQueries({ queryKey: ['vms'] })
          return result
        }}
        entityName="VMs"
        templateFilename="vms-template.csv"
        templateHeaders={['physicalServerId','name','type','vcpuCount','ramGb','diskGb','assignedProject','periodStart','periodEnd','osImage','notes']}
      />

      {/* Filters */}
      <div className="flex gap-3 flex-wrap">
        <div className="relative flex-1 min-w-48">
          <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--color-text-muted)]" />
          <input
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)]"
            placeholder="Search name, project, server…"
            value={search}
            onChange={e => setSearch(e.target.value)}
          />
        </div>
        <select
          className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
          value={serverFilter}
          onChange={e => { setServerFilter(e.target.value); setPage(0) }}
        >
          <option value="">All servers</option>
          {activeServers.map(s => <option key={s.id} value={s.id}>{s.hostname}</option>)}
        </select>
        <select
          className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
          value={statusFilter}
          onChange={e => { setStatusFilter(e.target.value); setPage(0) }}
        >
          {STATUS_OPTIONS.map(s => (
            <option key={s} value={s}>{s || 'All statuses'}</option>
          ))}
        </select>
      </div>

      {/* Table */}
      <Card padding="none">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-[var(--color-border)]">
                {['Name', 'Type', 'Status', 'Server', 'Resources', 'Project / User', 'Period'].map(h => (
                  <th key={h} className="px-4 py-3 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-5 py-10 text-center text-[var(--color-text-muted)]">
                    No virtual machines found
                  </td>
                </tr>
              ) : filtered.map(vm => <VmRow key={vm.id} vm={vm} />)}
            </tbody>
          </table>
        </div>

        {data && pageTotalPages(data) > 1 && (
          <div className="flex items-center justify-between px-5 py-3 border-t border-[var(--color-border)]">
            <span className="text-xs text-[var(--color-text-muted)]">
              Page {pageNumber(data) + 1} of {pageTotalPages(data)}
            </span>
            <div className="flex gap-2">
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Prev</Button>
              <Button variant="secondary" size="sm" disabled={page >= pageTotalPages(data) - 1} onClick={() => setPage(p => p + 1)}>Next</Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  )
}
