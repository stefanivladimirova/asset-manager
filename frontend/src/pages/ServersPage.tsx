import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router-dom'
import { Search, ChevronRight, AlertTriangle, Plus, ServerCrash } from 'lucide-react'
import { getServers, createServer, getAllServers, importServers } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { ServerStatusBadge, Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { ExportButton } from '@/components/ui/ExportButton'
import { ImportModal } from '@/components/ui/ImportModal'
import { exportJson, exportCsv } from '@/lib/exportUtils'
import type { ServerStatus } from '@/types'

const STATUS_OPTIONS: (ServerStatus | '')[] = [
  '', 'REQUESTED', 'APPROVED', 'ORDERED', 'DELIVERED',
  'INSTALLED', 'ACTIVE', 'MAINTENANCE', 'SUSPENDED', 'DECOMMISSIONED',
]

const EMPTY_FORM = {
  hostname: '',
  manufacturer: '', model: '', cpuSpecs: '', ramGb: '', diskSpecs: '',
  cpuCores: '', totalDiskGb: '',
  gpuSpecs: '', osHypervisor: '',
  locationBuilding: '', locationRoom: '', rackName: '', rackUnit: '',
  internalIp: '', publicIp: '', ipmiIp: '',
  purchaseDate: '', warrantyExpiryDate: '',
  purchasePriceExclVat: '', usefulLifeYears: '', monthlyPowerCost: '',
  supplierName: '', notes: '',
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div>
      <div className="text-xs font-semibold text-[var(--color-text-muted)] uppercase tracking-wider mb-3 pb-1 border-b border-[var(--color-border)]/50">
        {title}
      </div>
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {children}
      </div>
    </div>
  )
}

function RegisterForm({ onClose }: { onClose: () => void }) {
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [form, setForm] = useState(EMPTY_FORM)

  const f = (key: keyof typeof EMPTY_FORM) => ({
    value: form[key],
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
      setForm(prev => ({ ...prev, [key]: e.target.value })),
  })

  const create = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = { hostname: form.hostname }
      if (form.manufacturer) payload.manufacturer = form.manufacturer
      if (form.model) payload.model = form.model
      if (form.cpuSpecs) payload.cpuSpecs = form.cpuSpecs
      if (form.ramGb) payload.ramGb = parseInt(form.ramGb)
      if (form.diskSpecs) payload.diskSpecs = form.diskSpecs
      if (form.cpuCores) payload.cpuCores = parseInt(form.cpuCores)
      if (form.totalDiskGb) payload.totalDiskGb = parseInt(form.totalDiskGb)
      if (form.gpuSpecs) payload.gpuSpecs = form.gpuSpecs
      if (form.osHypervisor) payload.osHypervisor = form.osHypervisor
      if (form.locationBuilding) payload.locationBuilding = form.locationBuilding
      if (form.locationRoom) payload.locationRoom = form.locationRoom
      if (form.rackName) payload.rackName = form.rackName
      if (form.rackUnit) payload.rackUnit = form.rackUnit
      if (form.internalIp) payload.internalIp = form.internalIp
      if (form.publicIp) payload.publicIp = form.publicIp
      if (form.ipmiIp) payload.ipmiIp = form.ipmiIp
      if (form.purchaseDate) payload.purchaseDate = form.purchaseDate
      if (form.warrantyExpiryDate) payload.warrantyExpiryDate = form.warrantyExpiryDate
      if (form.purchasePriceExclVat) payload.purchasePriceExclVat = parseFloat(form.purchasePriceExclVat)
      if (form.usefulLifeYears) payload.usefulLifeYears = parseInt(form.usefulLifeYears)
      if (form.monthlyPowerCost) payload.monthlyPowerCost = parseFloat(form.monthlyPowerCost)
      if (form.supplierName) payload.supplierName = form.supplierName
      if (form.notes) payload.notes = form.notes
      return createServer(payload)
    },
    onSuccess: (server) => {
      qc.invalidateQueries({ queryKey: ['servers'] })
      navigate(`/servers/${server.id}`)
    },
  })

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <ServerCrash size={16} className="text-[var(--color-primary)]" />
            <CardTitle>Register new server</CardTitle>
          </div>
          <button
            onClick={() => setForm({
              hostname: `test-srv-${String(Math.floor(Math.random() * 90) + 10)}`,
              manufacturer: 'Dell', model: 'PowerEdge R750',
              cpuSpecs: '2× Intel Xeon Gold 6338 @ 2.00GHz', cpuCores: '48', ramGb: '256',
              diskSpecs: '4× 1.92TB SSD NVMe', totalDiskGb: '7680', gpuSpecs: '', osHypervisor: 'VMware ESXi 8.0',
              locationBuilding: 'Main Campus Block A', locationRoom: 'Server Room 101',
              rackName: 'RACK-A5', rackUnit: 'U20–U24',
              internalIp: `10.0.1.${Math.floor(Math.random() * 50) + 50}`, publicIp: '', ipmiIp: '',
              purchaseDate: '2025-01-15', warrantyExpiryDate: '2028-01-15',
              purchasePriceExclVat: '28000', usefulLifeYears: '5', monthlyPowerCost: '140',
              supplierName: 'Dell Technologies', notes: 'Test server for demo purposes.',
            })}
            className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
          >
            Prefill demo data
          </button>
        </div>
        <p className="text-xs text-[var(--color-text-muted)] mt-1">
          Only hostname is required. The server starts in <strong>REQUESTED</strong> status and moves through the approval workflow.
        </p>
      </CardHeader>

      <div className="space-y-6 mt-2">
        <Section title="Identity">
          <Input label="Hostname *" placeholder="srv-prod-01" required {...f('hostname')} />
          <Input label="Manufacturer" placeholder="Dell, HP, Lenovo…" {...f('manufacturer')} />
          <Input label="Model" placeholder="PowerEdge R750" {...f('model')} />
        </Section>

        <Section title="Hardware">
          <Input label="CPU" placeholder="2× Intel Xeon Gold 6338" {...f('cpuSpecs')} />
          <Input label="CPU Cores (total)" type="number" placeholder="48" {...f('cpuCores')} />
          <Input label="RAM (GB)" type="number" placeholder="256" {...f('ramGb')} />
          <Input label="Disk" placeholder="4× 1.92TB SSD NVMe" {...f('diskSpecs')} />
          <Input label="Total Disk (GB)" type="number" placeholder="7680" {...f('totalDiskGb')} />
          <Input label="GPU" placeholder="NVIDIA A100 80GB" {...f('gpuSpecs')} />
          <Input label="OS / Hypervisor" placeholder="VMware ESXi 8.0" {...f('osHypervisor')} />
        </Section>

        <Section title="Location">
          <Input label="Building" placeholder="Main Campus Block A" {...f('locationBuilding')} />
          <Input label="Room" placeholder="Server Room 101" {...f('locationRoom')} />
          <Input label="Rack name" placeholder="RACK-A3" {...f('rackName')} />
          <Input label="Rack unit" placeholder="U12–U16" {...f('rackUnit')} />
        </Section>

        <Section title="Network">
          <Input label="Internal IP" placeholder="10.0.1.50" {...f('internalIp')} />
          <Input label="Public IP" placeholder="193.0.0.10" {...f('publicIp')} />
          <Input label="IPMI / iDRAC IP" placeholder="10.0.2.50" {...f('ipmiIp')} />
        </Section>

        <Section title="Financial">
          <Input label="Purchase date" type="date" {...f('purchaseDate')} />
          <Input label="Warranty expiry" type="date" {...f('warrantyExpiryDate')} />
          <Input label="Purchase price (excl. VAT, €)" type="number" placeholder="45000" {...f('purchasePriceExclVat')} />
          <Input label="Useful life (years)" type="number" placeholder="5" {...f('usefulLifeYears')} />
          <Input label="Monthly power cost (€)" type="number" placeholder="120" {...f('monthlyPowerCost')} />
          <Input label="Supplier" placeholder="TechSupply Ltd." {...f('supplierName')} />
        </Section>

        {/* Notes */}
        <div>
          <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Notes</label>
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-sm text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={3}
            placeholder="Any additional notes about this server…"
            {...f('notes')}
          />
        </div>
      </div>

      <div className="flex gap-2 mt-6 pt-4 border-t border-[var(--color-border)]/50">
        <Button
          onClick={() => create.mutate()}
          disabled={!form.hostname.trim() || create.isPending}
        >
          {create.isPending ? 'Registering…' : 'Register server'}
        </Button>
        <Button variant="ghost" onClick={onClose}>Cancel</Button>
      </div>
      {create.isError && (
        <p className="text-xs text-red-400 mt-2">
          {(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to register server'}
        </p>
      )}
    </Card>
  )
}

export default function ServersPage() {
  const qc = useQueryClient()
  const [statusFilter, setStatusFilter] = useState<string>('')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [showForm, setShowForm] = useState(false)
  const [showImport, setShowImport] = useState(false)
  const [exportLoading, setExportLoading] = useState(false)

  const { data, isLoading, error } = useQuery({
    queryKey: ['servers', statusFilter, page],
    queryFn: () => getServers({ status: statusFilter || undefined, page, size: 20 }),
  })

  const filtered = data?.content.filter(s =>
    !search || s.hostname.toLowerCase().includes(search.toLowerCase()) ||
    (s.inventoryNumber?.toLowerCase().includes(search.toLowerCase()))
  ) ?? []

  if (isLoading) return <PageLoader />
  if (error) return <ErrorMessage message="Failed to load servers" />

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">Physical Servers</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">{(data?.page?.totalElements ?? data?.totalElements ?? 0)} servers registered</p>
        </div>
        <div className="flex items-center gap-2">
          <ExportButton
            loading={exportLoading}
            onExportJson={async () => {
              setExportLoading(true)
              const all = await getAllServers(); setExportLoading(false)
              exportJson('servers.json', all)
            }}
            onExportCsv={async () => {
              setExportLoading(true)
              const all = await getAllServers(); setExportLoading(false)
              exportCsv('servers.csv',
                ['hostname','status','manufacturer','model','ramGb','cpuCores','totalDiskGb','locationBuilding','locationRoom','warrantyExpired'],
                all.map(s => [s.hostname, s.status, s.manufacturer ?? '', s.model ?? '', s.ramGb ?? '', s.cpuCores ?? '', s.totalDiskGb ?? '', s.locationBuilding ?? '', s.locationRoom ?? '', s.warrantyExpired])
              )
            }}
          />
          <Button size="sm" onClick={() => setShowImport(true)} variant="secondary">Import</Button>
          <Button size="sm" onClick={() => setShowForm(s => !s)}>
            <Plus size={13} /> Register server
          </Button>
        </div>
      </div>

      {/* Registration form */}
      {showForm && <RegisterForm onClose={() => setShowForm(false)} />}

      <ImportModal
        open={showImport}
        onClose={() => setShowImport(false)}
        onImport={async (file) => {
          const result = await importServers(file)
          qc.invalidateQueries({ queryKey: ['servers'] })
          return result
        }}
        entityName="Servers"
        templateFilename="servers-template.csv"
        templateHeaders={['hostname','manufacturer','model','cpuCores','ramGb','totalDiskGb','locationBuilding','locationRoom','purchaseDate','warrantyExpiryDate','purchasePriceExclVat','usefulLifeYears','monthlyPowerCost','supplierName','notes']}
      />

      {/* Filters */}
      <div className="flex gap-3 flex-wrap">
        <div className="relative flex-1 min-w-48">
          <Search size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--color-text-muted)]" />
          <input
            className="w-full pl-9 pr-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)]"
            placeholder="Search hostname or inventory…"
            value={search}
            onChange={e => setSearch(e.target.value)}
          />
        </div>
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
                {['Hostname', 'Status', 'Inventory #', 'Model', 'RAM', 'Location', 'Warranty', ''].map(h => (
                  <th key={h} className="px-5 py-3 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-5 py-10 text-center text-[var(--color-text-muted)]">
                    No servers found
                  </td>
                </tr>
              ) : filtered.map(s => (
                <tr key={s.id} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)] transition-colors group">
                  <td className="px-5 py-3 font-medium text-[var(--color-text)]">{s.hostname}</td>
                  <td className="px-5 py-3"><ServerStatusBadge status={s.status} /></td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)] font-mono text-xs">{s.inventoryNumber ?? '—'}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">
                    {[s.manufacturer, s.model].filter(Boolean).join(' ') || '—'}
                  </td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.ramGb ? `${s.ramGb} GB` : '—'}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">
                    {[s.locationBuilding, s.locationRoom].filter(Boolean).join(' / ') || '—'}
                  </td>
                  <td className="px-5 py-3">
                    {s.warrantyExpired
                      ? <span className="flex items-center gap-1 text-xs text-red-400"><AlertTriangle size={11} /> Expired</span>
                      : <span className="text-xs text-emerald-400">Valid</span>
                    }
                  </td>
                  <td className="px-5 py-3">
                    <Link
                      to={`/servers/${s.id}`}
                      className="inline-flex items-center gap-1 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] opacity-0 group-hover:opacity-100 transition-opacity"
                    >
                      View <ChevronRight size={12} />
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        {data && (data.page?.totalPages ?? data.totalPages ?? 1) > 1 && (
          <div className="flex items-center justify-between px-5 py-3 border-t border-[var(--color-border)]">
            <span className="text-xs text-[var(--color-text-muted)]">
              Page {(data.page?.number ?? data.number ?? 0) + 1} of {data.page?.totalPages ?? data.totalPages ?? 1}
            </span>
            <div className="flex gap-2">
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Prev</Button>
              <Button variant="secondary" size="sm" disabled={page >= (data.page?.totalPages ?? data.totalPages ?? 1) - 1} onClick={() => setPage(p => p + 1)}>Next</Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  )
}
