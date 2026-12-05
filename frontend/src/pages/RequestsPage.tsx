import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { Plus, ChevronDown, ChevronUp, ClipboardList, Server, Copy } from 'lucide-react'
import { getRequests, getMyRequests, submitRequest, requestAction } from '@/lib/queries'
import { ExportButton } from '@/components/ui/ExportButton'
import { exportJson, exportCsv } from '@/lib/exportUtils'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import type { ResourceRequest, RequestStatus, RequestPriority } from '@/types'

const PRIORITY_VARIANT: Record<RequestPriority, string> = {
  LOW: 'muted', MEDIUM: 'info', HIGH: 'warning', CRITICAL: 'danger',
}
const STATUS_VARIANT: Record<RequestStatus, string> = {
  DRAFT: 'muted', SUBMITTED: 'info', REVIEWING: 'warning',
  APPROVED: 'success', REJECTED: 'danger', CANCELLED: 'muted', FULFILLED: 'success',
}

const EMPTY_FORM = {
  purpose: '', department: '', requiredCpu: '', requiredRamGb: '',
  requiredDiskGb: '', expectedUsers: '', priority: 'MEDIUM' as RequestPriority,
  justification: '', periodStart: '', periodEnd: '',
}

function RequestRow({ req, onDuplicate }: { req: ResourceRequest; onDuplicate: (r: ResourceRequest) => void }) {
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [expanded, setExpanded] = useState(false)
  const [rejectReason, setRejectReason] = useState('')
  const [showReject, setShowReject] = useState(false)

  const action = useMutation({
    mutationFn: (vars: { action: string; reason?: string }) =>
      requestAction(req.id, vars.action, vars.reason),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['requests'] })
      qc.invalidateQueries({ queryKey: ['requests-mine'] })
      setShowReject(false)
      setRejectReason('')
    },
  })

  const canAct = req.status === 'SUBMITTED' || req.status === 'REVIEWING'

  return (
    <div className="border-b border-[var(--color-border)]/50 last:border-0">
      <div
        className="flex items-center gap-4 px-5 py-4 hover:bg-[var(--color-surface-2)] cursor-pointer transition-colors"
        onClick={() => setExpanded(e => !e)}
      >
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="text-sm font-medium text-[var(--color-text)] truncate">{req.purpose}</span>
            {req.priority && (
              <Badge variant={PRIORITY_VARIANT[req.priority] as never}>{req.priority}</Badge>
            )}
            <Badge variant={STATUS_VARIANT[req.status] as never}>{req.status.replace('_', ' ')}</Badge>
          </div>
          <div className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {req.requesterUsername}
            {req.department && ` · ${req.department}`}
            {' · '}{new Date(req.createdAt).toLocaleDateString()}
          </div>
        </div>
        <div className="text-[var(--color-text-muted)] shrink-0">
          {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
        </div>
      </div>

      {expanded && (
        <div className="px-5 pb-5 bg-[var(--color-surface-2)]/30 border-t border-[var(--color-border)]/30"
          onClick={e => e.stopPropagation()}>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mt-4 text-xs">
            {[
              ['CPU', req.requiredCpu ? `${req.requiredCpu} cores` : '—'],
              ['RAM', req.requiredRamGb ? `${req.requiredRamGb} GB` : '—'],
              ['Disk', req.requiredDiskGb ? `${req.requiredDiskGb} GB` : '—'],
              ['Users', req.expectedUsers ?? '—'],
              ['Period start', req.periodStart ?? '—'],
              ['Period end', req.periodEnd ?? '—'],
              ['Created', new Date(req.createdAt).toLocaleString()],
              ['Updated', req.updatedAt ? new Date(req.updatedAt).toLocaleString() : '—'],
            ].map(([label, value]) => (
              <div key={label as string}>
                <div className="text-[var(--color-text-muted)]">{label}</div>
                <div className="font-medium text-[var(--color-text)] mt-0.5">{value as string}</div>
              </div>
            ))}
          </div>

          {req.justification && (
            <div className="mt-3 text-xs">
              <div className="text-[var(--color-text-muted)] mb-1">Justification</div>
              <p className="text-[var(--color-text)] bg-[var(--color-surface)] rounded-lg px-3 py-2 border border-[var(--color-border)]/50">
                {req.justification}
              </p>
            </div>
          )}

          {canAct && !showReject && (
            <div className="flex gap-2 mt-4">
              {req.status === 'SUBMITTED' && (
                <Button size="sm" variant="secondary"
                  onClick={() => action.mutate({ action: 'START_REVIEW' })}
                  disabled={action.isPending}>
                  Start Review
                </Button>
              )}
              <Button size="sm"
                onClick={() => action.mutate({ action: 'APPROVE' })}
                disabled={action.isPending}>
                Approve
              </Button>
              <Button size="sm" variant="ghost"
                onClick={() => setShowReject(true)}>
                Reject
              </Button>
            </div>
          )}

          {req.status === 'APPROVED' && (
            <div className="mt-4">
              <Button
                size="sm"
                onClick={() => navigate(`/vms?fromRequest=${req.id}`)}
              >
                <Server size={12} /> Provision VM
              </Button>
            </div>
          )}

          <div className="mt-3 pt-3 border-t border-[var(--color-border)]/30">
            <button
              onClick={() => onDuplicate(req)}
              className="text-xs text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors flex items-center gap-1"
            >
              <Copy size={11} /> Duplicate as new request
            </button>
          </div>

          {showReject && (
            <div className="mt-4 space-y-2">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Rejection reason</label>
              <textarea
                className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
                rows={2}
                placeholder="Explain why this request is being rejected…"
                value={rejectReason}
                onChange={e => setRejectReason(e.target.value)}
              />
              <div className="flex gap-2">
                <Button size="sm" variant="ghost"
                  onClick={() => action.mutate({ action: 'REJECT', reason: rejectReason })}
                  disabled={action.isPending}>
                  {action.isPending ? 'Rejecting…' : 'Confirm Reject'}
                </Button>
                <Button size="sm" variant="secondary" onClick={() => setShowReject(false)}>Cancel</Button>
              </div>
            </div>
          )}
          {action.isError && (
            <p className="text-xs text-red-400 mt-2">Action failed — you may not have permission</p>
          )}
        </div>
      )}
    </div>
  )
}

function NewRequestForm({ onClose, initialData }: { onClose: () => void; initialData?: ResourceRequest }) {
  const qc = useQueryClient()
  const [form, setForm] = useState(() => initialData ? {
    purpose: initialData.purpose,
    department: initialData.department ?? '',
    requiredCpu: initialData.requiredCpu != null ? String(initialData.requiredCpu) : '',
    requiredRamGb: initialData.requiredRamGb != null ? String(initialData.requiredRamGb) : '',
    requiredDiskGb: initialData.requiredDiskGb != null ? String(initialData.requiredDiskGb) : '',
    expectedUsers: initialData.expectedUsers != null ? String(initialData.expectedUsers) : '',
    priority: initialData.priority ?? 'MEDIUM' as RequestPriority,
    justification: initialData.justification ?? '',
    periodStart: initialData.periodStart ?? '',
    periodEnd: initialData.periodEnd ?? '',
  } : EMPTY_FORM)

  const f = (key: keyof typeof EMPTY_FORM) => ({
    value: form[key] as string,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) =>
      setForm(prev => ({ ...prev, [key]: e.target.value })),
  })

  const create = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = { purpose: form.purpose }
      if (form.department) payload.department = form.department
      if (form.requiredCpu) payload.requiredCpu = parseInt(form.requiredCpu)
      if (form.requiredRamGb) payload.requiredRamGb = parseInt(form.requiredRamGb)
      if (form.requiredDiskGb) payload.requiredDiskGb = parseInt(form.requiredDiskGb)
      if (form.expectedUsers) payload.expectedUsers = parseInt(form.expectedUsers)
      payload.priority = form.priority
      if (form.justification) payload.justification = form.justification
      if (form.periodStart) payload.periodStart = form.periodStart
      if (form.periodEnd) payload.periodEnd = form.periodEnd
      return submitRequest(payload)
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['requests'] })
      qc.invalidateQueries({ queryKey: ['requests-mine'] })
      onClose()
    },
  })

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center justify-between">
          <CardTitle>New resource request</CardTitle>
          <button
            onClick={() => setForm({
              purpose: 'ML training workload for research project',
              department: 'Research & Development',
              requiredCpu: '16', requiredRamGb: '64', requiredDiskGb: '500',
              expectedUsers: '3', priority: 'HIGH' as RequestPriority,
              justification: 'GPU-intensive model training requires dedicated compute resources unavailable on shared infrastructure.',
              periodStart: '2027-01-01', periodEnd: '2027-06-30',
            })}
            className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
          >
            Prefill demo data
          </button>
        </div>
        <p className="text-xs text-[var(--color-text-muted)] mt-1">
          Describe the compute resources you need. The request will be reviewed and approved by department management.
        </p>
      </CardHeader>

      <div className="space-y-4 mt-2">
        <Input label="Purpose *" placeholder="ML training cluster for research project X" required
          {...f('purpose')} />
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Input label="Department" placeholder="Computer Science" {...f('department')} />
          <div className="flex flex-col gap-1.5">
            <label className="text-xs font-medium text-[var(--color-text-muted)]">Priority</label>
            <select
              className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
              value={form.priority}
              onChange={e => setForm(f => ({ ...f, priority: e.target.value as RequestPriority }))}
            >
              {(['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'] as RequestPriority[]).map(p => (
                <option key={p} value={p}>{p}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
          <Input label="CPU cores" type="number" placeholder="16" {...f('requiredCpu')} />
          <Input label="RAM (GB)" type="number" placeholder="64" {...f('requiredRamGb')} />
          <Input label="Disk (GB)" type="number" placeholder="500" {...f('requiredDiskGb')} />
          <Input label="Expected users" type="number" placeholder="5" {...f('expectedUsers')} />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <Input label="Period start" type="date" {...f('periodStart')} />
          <Input label="Period end" type="date" {...f('periodEnd')} />
        </div>

        <div className="flex flex-col gap-1.5">
          <label className="text-xs font-medium text-[var(--color-text-muted)]">Justification</label>
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-sm text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={3}
            placeholder="Why is this resource needed? Include project details, expected workload…"
            value={form.justification}
            onChange={e => setForm(f => ({ ...f, justification: e.target.value }))}
          />
        </div>
      </div>

      <div className="flex gap-2 mt-5 pt-4 border-t border-[var(--color-border)]/50">
        <Button onClick={() => create.mutate()} disabled={!form.purpose.trim() || create.isPending}>
          {create.isPending ? 'Submitting…' : 'Submit request'}
        </Button>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
      </div>
      {create.isError && (
        <p className="text-xs text-red-400 mt-2">
          {(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to submit request'}
        </p>
      )}
    </Card>
  )
}

export default function RequestsPage() {
  const [tab, setTab] = useState<'all' | 'mine'>('all')
  const [showForm, setShowForm] = useState(false)
  const [duplicateSource, setDuplicateSource] = useState<ResourceRequest | undefined>(undefined)

  const handleDuplicate = (req: ResourceRequest) => {
    setDuplicateSource(req)
    setShowForm(true)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const handleCloseForm = () => {
    setShowForm(false)
    setDuplicateSource(undefined)
  }

  const allQuery = useQuery({ queryKey: ['requests'], queryFn: getRequests })
  const mineQuery = useQuery({ queryKey: ['requests-mine'], queryFn: getMyRequests })

  const active = tab === 'all' ? allQuery : mineQuery
  const requests = active.data ?? []

  const counts = {
    submitted: requests.filter(r => r.status === 'SUBMITTED').length,
    underReview: requests.filter(r => r.status === 'REVIEWING').length,
    approved: requests.filter(r => r.status === 'APPROVED').length,
  }

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">Resource Requests</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {requests.length} requests
            {counts.submitted > 0 && ` · ${counts.submitted} pending review`}
            {counts.underReview > 0 && ` · ${counts.underReview} under review`}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <ExportButton
            onExportJson={() => exportJson('requests.json', requests)}
            onExportCsv={() => exportCsv('requests.csv',
              ['purpose','department','priority','status','requiredCpu','requiredRamGb','requiredDiskGb','periodStart','periodEnd','createdAt'],
              requests.map(r => [r.purpose, r.department ?? '', r.priority, r.status, r.requiredCpu ?? '', r.requiredRamGb ?? '', r.requiredDiskGb ?? '', r.periodStart ?? '', r.periodEnd ?? '', r.createdAt])
            )}
          />
          <Button size="sm" onClick={() => { setDuplicateSource(undefined); setShowForm(s => !s) }}>
            <Plus size={13} /> New request
          </Button>
        </div>
      </div>

      {showForm && <NewRequestForm onClose={handleCloseForm} initialData={duplicateSource} />}

      {/* Tabs */}
      <div className="flex gap-1 p-1 bg-[var(--color-surface-2)] rounded-lg w-fit">
        {(['all', 'mine'] as const).map(t => (
          <button key={t}
            onClick={() => setTab(t)}
            className={`px-4 py-1.5 rounded-md text-xs font-medium transition-colors ${
              tab === t
                ? 'bg-[var(--color-surface)] text-[var(--color-text)] shadow-sm'
                : 'text-[var(--color-text-muted)] hover:text-[var(--color-text)]'
            }`}
          >
            {t === 'all' ? 'All Requests' : 'My Requests'}
          </button>
        ))}
      </div>

      {active.isLoading && <PageLoader />}
      {active.error && (active.error as { response?: { status?: number } })?.response?.status !== 403
        && <ErrorMessage message="Failed to load requests" />}

      {!active.isLoading && (
        <Card padding="none">
          <div className="px-5 py-4 border-b border-[var(--color-border)] flex items-center gap-3">
            <ClipboardList size={15} className="text-[var(--color-text-muted)]" />
            <CardTitle>{tab === 'all' ? 'All requests' : 'My requests'}</CardTitle>
            <Badge variant="muted">{requests.length}</Badge>
          </div>
          {requests.length === 0 ? (
            <div className="flex flex-col items-center justify-center h-32 text-[var(--color-text-muted)]">
              <p className="text-sm">No requests found</p>
            </div>
          ) : (
            requests.map(r => <RequestRow key={r.id} req={r} onDuplicate={handleDuplicate} />)
          )}
        </Card>
      )}
    </div>
  )
}
