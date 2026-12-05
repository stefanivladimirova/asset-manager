import { useState, useRef } from 'react'
import { useParams, Link } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  ArrowLeft, ChevronRight, Upload, Download, Trash2, ExternalLink,
  Paperclip, Link2, Wrench, AlertTriangle, History, FileText, Camera, X, Copy,
} from 'lucide-react'
import {
  getServer, getServerTransitions, postServerTransition,
  recordDelivery, recordInstallation, recordActivation,
  getServerDocuments, uploadServerDocument, deleteServerDocument,
  downloadServerDocument, updateServer, getServers,
  getDeliveryDocuments, getHardwareHistory, recordHardwareUpgrade,
  decommissionServer, getDecommissionHistory, getVms,
  getRepairCosts, recordRepairCost,
  uploadServerPicture, deleteServerPicture,
} from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { ServerStatusBadge, Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'

const AVAILABLE_EVENTS: Record<string, string[]> = {
  REQUESTED:      ['APPROVE'],
  APPROVED:       ['ORDER'],
  ORDERED:        ['DELIVER'],
  DELIVERED:      ['INSTALL'],
  INSTALLED:      ['ACTIVATE'],
  ACTIVE:         ['START_MAINTENANCE', 'SUSPEND', 'DECOMMISSION'],
  MAINTENANCE:    ['FINISH_MAINTENANCE'],
  SUSPENDED:      ['RESUME', 'DECOMMISSION'],
  DECOMMISSIONED: [],
}

function InfoRow({ label, value }: { label: string; value?: string | number | null }) {
  return (
    <div className="flex gap-4 py-2.5 border-b border-[var(--color-border)]/50 last:border-0">
      <span className="text-xs text-[var(--color-text-muted)] w-40 shrink-0">{label}</span>
      <span className="text-xs text-[var(--color-text)] font-medium">{value ?? '—'}</span>
    </div>
  )
}

const EMPTY_DELIVERY = {
  serialNumber: '', purchaseDate: '', warrantyExpiryDate: '',
  purchasePriceExclVat: '', usefulLifeYears: '', accountingNumber: '', notes: '',
}
const EMPTY_INSTALL = {
  locationBuilding: '', locationRoom: '', rackName: '', rackUnit: '',
  internalIp: '', ipmiIp: '', osHypervisor: '', notes: '',
}
const EMPTY_UPGRADE = {
  changeType: 'UPGRADE', component: 'RAM', oldValue: '', newValue: '', cost: '', notes: '',
}
const EMPTY_DECOMMISSION = {
  reason: '', vmDisposition: 'DELETED', targetServerId: '', notes: '', totpCode: '',
}

type DetailTab = 'hardware' | 'location' | 'financial' | 'documents' | 'delivery' | 'upgrades' | 'repairs' | 'decommission'

export default function ServerDetailPage() {
  const { id } = useParams<{ id: string }>()
  const qc = useQueryClient()
  const [notes, setNotes] = useState('')
  const [selectedEvent, setSelectedEvent] = useState('')
  const [delivery, setDelivery] = useState(EMPTY_DELIVERY)
  const [install, setInstall] = useState(EMPTY_INSTALL)
  const [showLinksForm, setShowLinksForm] = useState(false)
  const [links, setLinks] = useState({ warrantyCardUrl: '', invoiceUrl: '', datasheetUrl: '', remoteConsoleUrl: '', monitoringUrl: '' })
  const [activeTab, setActiveTab] = useState<DetailTab>('hardware')
  const [showUpgradeForm, setShowUpgradeForm] = useState(false)
  const [upgrade, setUpgrade] = useState(EMPTY_UPGRADE)
  const [decommission, setDecommission] = useState(EMPTY_DECOMMISSION)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const pictureInputRef = useRef<HTMLInputElement>(null)
  const [repair, setRepair] = useState({ repairDate: '', amount: '', description: '', underWarranty: false })
  const [showWarrantyExtend, setShowWarrantyExtend] = useState(false)
  const [newWarrantyDate, setNewWarrantyDate] = useState('')

  const { data: server, isLoading, error } = useQuery({
    queryKey: ['server', id],
    queryFn: () => getServer(id!),
    enabled: !!id,
  })

  const { data: transitions } = useQuery({
    queryKey: ['server-transitions', id],
    queryFn: () => getServerTransitions(id!),
    enabled: !!id,
  })

  const { data: attachments } = useQuery({
    queryKey: ['server-attachments', id],
    queryFn: () => getServerDocuments(id!),
    enabled: !!id,
  })

  const { data: deliveryDocs } = useQuery({
    queryKey: ['server-delivery-docs', id],
    queryFn: () => getDeliveryDocuments(id!),
    enabled: !!id && activeTab === 'delivery',
  })

  const { data: hardwareHistory } = useQuery({
    queryKey: ['server-hw-history', id],
    queryFn: () => getHardwareHistory(id!),
    enabled: !!id && activeTab === 'upgrades',
  })

  const { data: decommHistory } = useQuery({
    queryKey: ['server-decommission-history', id],
    queryFn: () => getDecommissionHistory(id!),
    enabled: !!id && activeTab === 'decommission',
  })

  const { data: repairCosts } = useQuery({
    queryKey: ['repair-costs', id],
    queryFn: () => getRepairCosts(id!),
    enabled: !!id && activeTab === 'repairs',
  })

  const { data: activeServers } = useQuery({
    queryKey: ['servers', { status: 'ACTIVE' }],
    queryFn: () => getServers({ status: 'ACTIVE', size: 100 }),
    enabled: !!id && activeTab === 'decommission',
  })

  const { data: serverVms } = useQuery({
    queryKey: ['vms', { physicalServerId: id }],
    queryFn: () => getVms({ physicalServerId: id }),
    enabled: !!id,
  })

  const uploadMutation = useMutation({
    mutationFn: (file: File) => uploadServerDocument(id!, file),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['server-attachments', id] }),
  })

  const uploadPictureMutation = useMutation({
    mutationFn: (file: File) => uploadServerPicture(id!, file),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['server', id] }),
  })

  const deletePictureMutation = useMutation({
    mutationFn: () => deleteServerPicture(id!),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['server', id] }),
  })

  const deleteAttachmentMutation = useMutation({
    mutationFn: (docId: number) => deleteServerDocument(id!, docId),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['server-attachments', id] }),
  })

  const saveLinksMutation = useMutation({
    mutationFn: () => updateServer(id!, {
      warrantyCardUrl: links.warrantyCardUrl || null,
      invoiceUrl: links.invoiceUrl || null,
      datasheetUrl: links.datasheetUrl || null,
      remoteConsoleUrl: links.remoteConsoleUrl || null,
      monitoringUrl: links.monitoringUrl || null,
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['server', id] })
      setShowLinksForm(false)
    },
  })

  const upgradeMutation = useMutation({
    mutationFn: () => recordHardwareUpgrade(id!, {
      changeType: upgrade.changeType,
      component: upgrade.component,
      newValue: upgrade.newValue,
      oldValue: upgrade.oldValue || undefined,
      cost: upgrade.cost ? parseFloat(upgrade.cost) : undefined,
      notes: upgrade.notes || undefined,
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['server-hw-history', id] })
      setUpgrade(EMPTY_UPGRADE)
      setShowUpgradeForm(false)
    },
  })

  const decommissionMutation = useMutation({
    mutationFn: () => decommissionServer(id!, {
      reason: decommission.reason,
      vmDisposition: decommission.vmDisposition,
      totpCode: decommission.totpCode,
      targetServerId: decommission.targetServerId || undefined,
      notes: decommission.notes || undefined,
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['server', id] })
      qc.invalidateQueries({ queryKey: ['server-transitions', id] })
      qc.invalidateQueries({ queryKey: ['server-decommission-history', id] })
      setDecommission(EMPTY_DECOMMISSION)
      setSelectedEvent('')
    },
  })

  const repairMutation = useMutation({
    mutationFn: () => recordRepairCost(id!, {
      repairDate: repair.repairDate,
      amount: parseFloat(repair.amount),
      description: repair.description,
      underWarranty: repair.underWarranty,
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['repair-costs', id] })
      qc.invalidateQueries({ queryKey: ['depreciation', id] })
      setRepair({ repairDate: '', amount: '', description: '', underWarranty: false })
    },
  })

  const warrantyExtendMutation = useMutation({
    mutationFn: () => updateServer(id!, { warrantyExpiryDate: newWarrantyDate }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['server', id] })
      qc.invalidateQueries({ queryKey: ['warranty-alerts'] })
      setShowWarrantyExtend(false)
      setNewWarrantyDate('')
    },
  })

  const reset = () => {
    setNotes('')
    setSelectedEvent('')
    setDelivery(EMPTY_DELIVERY)
    setInstall(EMPTY_INSTALL)
    qc.invalidateQueries({ queryKey: ['server', id] })
    qc.invalidateQueries({ queryKey: ['server-transitions', id] })
  }

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (file) uploadMutation.mutate(file)
    e.target.value = ''
  }

  const openLinksForm = () => {
    setLinks({
      warrantyCardUrl: server?.warrantyCardUrl ?? '',
      invoiceUrl: server?.invoiceUrl ?? '',
      datasheetUrl: server?.datasheetUrl ?? '',
      remoteConsoleUrl: server?.remoteConsoleUrl ?? '',
      monitoringUrl: server?.monitoringUrl ?? '',
    })
    setShowLinksForm(true)
  }

  const mutation = useMutation({
    mutationFn: () => postServerTransition(id!, selectedEvent, notes || undefined),
    onSuccess: reset,
  })

  const deliverMutation = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = {
        serialNumber: delivery.serialNumber,
        purchaseDate: delivery.purchaseDate,
      }
      if (delivery.warrantyExpiryDate) payload.warrantyExpiryDate = delivery.warrantyExpiryDate
      if (delivery.purchasePriceExclVat) payload.purchasePriceExclVat = parseFloat(delivery.purchasePriceExclVat)
      if (delivery.usefulLifeYears) payload.usefulLifeYears = parseInt(delivery.usefulLifeYears)
      if (delivery.accountingNumber) payload.accountingNumber = delivery.accountingNumber
      if (delivery.notes) payload.notes = delivery.notes
      return recordDelivery(id!, payload)
    },
    onSuccess: reset,
  })

  const installMutation = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = {}
      if (install.locationBuilding) payload.locationBuilding = install.locationBuilding
      if (install.locationRoom) payload.locationRoom = install.locationRoom
      if (install.rackName) payload.rackName = install.rackName
      if (install.rackUnit) payload.rackUnit = install.rackUnit
      if (install.internalIp) payload.internalIp = install.internalIp
      if (install.ipmiIp) payload.ipmiIp = install.ipmiIp
      if (install.osHypervisor) payload.osHypervisor = install.osHypervisor
      if (install.notes) payload.notes = install.notes
      return recordInstallation(id!, payload)
    },
    onSuccess: reset,
  })

  const activateMutation = useMutation({
    mutationFn: () => recordActivation(id!, notes || undefined),
    onSuccess: reset,
  })

  if (isLoading) return <PageLoader />
  if (error || !server) return <ErrorMessage message="Server not found" />

  const events = AVAILABLE_EVENTS[server.status] ?? []

  const df = (key: keyof typeof EMPTY_DELIVERY) => ({
    value: delivery[key],
    onChange: (e: React.ChangeEvent<HTMLInputElement>) =>
      setDelivery(p => ({ ...p, [key]: e.target.value })),
  })
  const inf = (key: keyof typeof EMPTY_INSTALL) => ({
    value: install[key],
    onChange: (e: React.ChangeEvent<HTMLInputElement>) =>
      setInstall(p => ({ ...p, [key]: e.target.value })),
  })

  const renderEventForm = () => {
    if (!selectedEvent) return null

    if (selectedEvent === 'DECOMMISSION') {
      return (
        <div className="space-y-3">
          <div className="rounded-lg bg-red-500/10 border border-red-500/30 px-3 py-2 text-xs text-red-400">
            This action is irreversible. All VMs will be affected. MFA code required.
          </div>
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={2} placeholder="Reason for decommission *"
            value={decommission.reason}
            onChange={e => setDecommission(p => ({ ...p, reason: e.target.value }))}
          />
          <div>
            <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">VM disposition *</label>
            <select
              className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
              value={decommission.vmDisposition}
              onChange={e => setDecommission(p => ({ ...p, vmDisposition: e.target.value }))}
            >
              <option value="DELETED">Delete all VMs</option>
              <option value="MIGRATED">Migrate VMs to another server</option>
            </select>
          </div>
          {decommission.vmDisposition === 'MIGRATED' && (
            <div>
              <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Target server *</label>
              <select className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={decommission.targetServerId}
                onChange={e => setDecommission(p => ({ ...p, targetServerId: e.target.value }))}>
                <option value="">— select target server —</option>
                {activeServers?.content?.filter(s => s.id !== id).map(s => (
                  <option key={s.id} value={s.id}>{s.hostname} ({s.manufacturer} {s.model})</option>
                ))}
              </select>
            </div>
          )}
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={2} placeholder="Additional notes (optional)"
            value={decommission.notes}
            onChange={e => setDecommission(p => ({ ...p, notes: e.target.value }))}
          />
          <Input label="MFA / TOTP code *" placeholder="6-digit code from authenticator app"
            value={decommission.totpCode}
            onChange={e => setDecommission(p => ({ ...p, totpCode: e.target.value }))} />
          <Button
            size="sm" className="w-full justify-center bg-red-600 hover:bg-red-700 border-red-600"
            onClick={() => decommissionMutation.mutate()}
            disabled={!decommission.reason || !decommission.totpCode || decommissionMutation.isPending ||
              (decommission.vmDisposition === 'MIGRATED' && !decommission.targetServerId)}
          >
            {decommissionMutation.isPending ? 'Decommissioning…' : 'Confirm decommission'}
          </Button>
          {decommissionMutation.isError && (
            <p className="text-xs text-red-400">
              {(decommissionMutation.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed — check TOTP code'}
            </p>
          )}
        </div>
      )
    }

    if (selectedEvent === 'DELIVER') {
      return (
        <div className="space-y-3">
          <Input label="Serial number *" placeholder="SN-123456" required {...df('serialNumber')} />
          <Input label="Purchase date *" type="date" required {...df('purchaseDate')} />
          <Input label="Warranty expiry" type="date" {...df('warrantyExpiryDate')} />
          <Input label="Purchase price excl. VAT (€)" type="number" placeholder="45000" {...df('purchasePriceExclVat')} />
          <Input label="Useful life (years)" type="number" placeholder="5" {...df('usefulLifeYears')} />
          <Input label="Accounting number" placeholder="ACC-2024-001" {...df('accountingNumber')} />
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={2} placeholder="Notes (optional)"
            value={delivery.notes}
            onChange={e => setDelivery(p => ({ ...p, notes: e.target.value }))}
          />
          <Button size="sm" className="w-full justify-center"
            onClick={() => deliverMutation.mutate()}
            disabled={!delivery.serialNumber || !delivery.purchaseDate || deliverMutation.isPending}
          >
            {deliverMutation.isPending ? 'Recording…' : 'Record delivery'}
          </Button>
          {deliverMutation.isError && <p className="text-xs text-red-400">Failed to record delivery</p>}
        </div>
      )
    }

    if (selectedEvent === 'INSTALL') {
      return (
        <div className="space-y-3">
          <Input label="Building" placeholder="Main Campus Block A" {...inf('locationBuilding')} />
          <Input label="Room" placeholder="Server Room 101" {...inf('locationRoom')} />
          <Input label="Rack name" placeholder="RACK-A3" {...inf('rackName')} />
          <Input label="Rack unit" placeholder="U12–U16" {...inf('rackUnit')} />
          <Input label="Internal IP" placeholder="10.0.1.50" {...inf('internalIp')} />
          <Input label="IPMI IP" placeholder="10.0.2.50" {...inf('ipmiIp')} />
          <Input label="OS / Hypervisor" placeholder="VMware ESXi 8.0" {...inf('osHypervisor')} />
          <textarea
            className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
            rows={2} placeholder="Notes (optional)"
            value={install.notes}
            onChange={e => setInstall(p => ({ ...p, notes: e.target.value }))}
          />
          <Button size="sm" className="w-full justify-center"
            onClick={() => installMutation.mutate()}
            disabled={installMutation.isPending}
          >
            {installMutation.isPending ? 'Recording…' : 'Record installation'}
          </Button>
          {installMutation.isError && <p className="text-xs text-red-400">Failed to record installation</p>}
        </div>
      )
    }

    return (
      <>
        <textarea
          className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
          rows={2} placeholder="Notes (optional)"
          value={notes}
          onChange={e => setNotes(e.target.value)}
        />
        <Button
          size="sm" className="w-full justify-center"
          onClick={() => selectedEvent === 'ACTIVATE' ? activateMutation.mutate() : mutation.mutate()}
          disabled={mutation.isPending || activateMutation.isPending}
        >
          {(mutation.isPending || activateMutation.isPending) ? 'Applying…' : `Apply ${selectedEvent}`}
        </Button>
        {(mutation.isError || activateMutation.isError) && (
          <p className="text-xs text-red-400">Failed to apply transition</p>
        )}
      </>
    )
  }

  const tabs: { key: DetailTab; label: string; icon: React.ReactNode }[] = [
    { key: 'hardware',     label: 'Hardware',    icon: <Wrench size={12} /> },
    { key: 'location',     label: 'Location',    icon: null },
    { key: 'financial',    label: 'Financial',   icon: null },
    { key: 'documents',    label: 'Documents',   icon: <Paperclip size={12} /> },
    { key: 'delivery',     label: 'Delivery docs', icon: <FileText size={12} /> },
    { key: 'upgrades',     label: 'HW history',  icon: <History size={12} /> },
    { key: 'repairs',      label: 'Repairs',     icon: <Wrench size={12} /> },
    { key: 'decommission', label: 'Decommission', icon: <AlertTriangle size={12} /> },
  ]

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex items-center gap-3">
        <Link to="/servers" className="text-[var(--color-text-muted)] hover:text-[var(--color-text)]">
          <ArrowLeft size={16} />
        </Link>
        {/* Server picture thumbnail */}
        <div className="relative group shrink-0">
          {server.pictureUrl ? (
            <>
              <img
                src={server.pictureUrl}
                alt={server.hostname}
                className="w-14 h-14 rounded-lg object-cover border border-[var(--color-border)]"
              />
              <div className="absolute inset-0 rounded-lg bg-black/50 opacity-0 group-hover:opacity-100 transition-opacity flex items-center justify-center gap-1">
                <button
                  onClick={() => pictureInputRef.current?.click()}
                  className="text-white hover:text-[var(--color-primary)] p-1"
                  title="Replace picture"
                >
                  <Camera size={12} />
                </button>
                <button
                  onClick={() => deletePictureMutation.mutate()}
                  className="text-white hover:text-red-400 p-1"
                  title="Remove picture"
                  disabled={deletePictureMutation.isPending}
                >
                  <X size={12} />
                </button>
              </div>
            </>
          ) : (
            <button
              onClick={() => pictureInputRef.current?.click()}
              className="w-14 h-14 rounded-lg border-2 border-dashed border-[var(--color-border)] hover:border-[var(--color-primary)] flex flex-col items-center justify-center gap-1 text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors"
              title="Upload server picture"
            >
              <Camera size={16} />
              <span className="text-[9px] leading-none">Photo</span>
            </button>
          )}
          <input
            ref={pictureInputRef}
            type="file"
            accept="image/*"
            className="hidden"
            onChange={e => {
              const file = e.target.files?.[0]
              if (file) uploadPictureMutation.mutate(file)
              e.target.value = ''
            }}
          />
        </div>
        <div className="flex-1">
          <div className="flex items-center gap-3">
            <h1 className="text-lg font-bold text-[var(--color-text)]">{server.hostname}</h1>
            <ServerStatusBadge status={server.status} />
            {server.warrantyExpired && <Badge variant="danger">Warranty expired</Badge>}
          </div>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {server.inventoryNumber ?? 'No inventory number'} · {server.manufacturer} {server.model}
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        {/* Left column: tabbed detail cards */}
        <div className="lg:col-span-2 space-y-4">

          {/* Tab bar */}
          <div className="flex gap-1 flex-wrap border-b border-[var(--color-border)]">
            {tabs.map(t => (
              <button
                key={t.key}
                onClick={() => setActiveTab(t.key)}
                className={`flex items-center gap-1.5 px-3 py-2 text-xs font-medium border-b-2 transition-colors -mb-px ${
                  activeTab === t.key
                    ? 'border-[var(--color-primary)] text-[var(--color-primary)]'
                    : 'border-transparent text-[var(--color-text-muted)] hover:text-[var(--color-text)]'
                } ${t.key === 'decommission' ? 'text-red-400 hover:text-red-300' : ''}`}
              >
                {t.icon}{t.label}
              </button>
            ))}
          </div>

          {/* Hardware tab */}
          {activeTab === 'hardware' && (
            <Card>
              <CardHeader><CardTitle>Hardware</CardTitle></CardHeader>
              <InfoRow label="CPU"             value={server.cpuSpecs} />
              <InfoRow label="CPU Cores"       value={server.cpuCores != null ? `${server.cpuCores} cores` : null} />
              <InfoRow label="RAM"             value={server.ramGb ? `${server.ramGb} GB` : null} />
              <InfoRow label="Disk"            value={server.diskSpecs} />
              <InfoRow label="Total Disk"      value={server.totalDiskGb != null ? `${server.totalDiskGb} GB` : null} />
              <InfoRow label="GPU"             value={server.gpuSpecs} />
              <InfoRow label="OS / Hypervisor" value={server.osHypervisor} />
              <InfoRow label="Serial number"   value={server.serialNumber} />
            </Card>
          )}

          {/* Location tab */}
          {activeTab === 'location' && (
            <Card>
              <CardHeader><CardTitle>Location &amp; Network</CardTitle></CardHeader>
              <InfoRow label="Building"    value={server.locationBuilding} />
              <InfoRow label="Room"        value={server.locationRoom} />
              <InfoRow label="Rack"        value={server.rackName} />
              <InfoRow label="Internal IP" value={server.internalIp} />
              <InfoRow label="Public IP"   value={server.publicIp} />
              <InfoRow label="IPMI IP"     value={server.ipmiIp} />
            </Card>
          )}

          {/* Financial tab */}
          {activeTab === 'financial' && (
            <Card>
              <CardHeader><CardTitle>Financial</CardTitle></CardHeader>
              <InfoRow label="Purchase date"       value={server.purchaseDate} />
              <InfoRow label="Purchase price"      value={server.purchasePriceExclVat != null ? `€${server.purchasePriceExclVat.toLocaleString()}` : null} />
              <InfoRow label="Useful life"         value={server.usefulLifeYears ? `${server.usefulLifeYears} years` : null} />
              <InfoRow label="Annual depreciation" value={server.annualDepreciation != null ? `€${server.annualDepreciation.toLocaleString()}` : null} />
              <InfoRow label="Current book value"  value={server.currentBookValue != null ? `€${server.currentBookValue.toLocaleString()}` : null} />
              <InfoRow label="Warranty expiry" value={server.warrantyExpiryDate} />
              {!showWarrantyExtend ? (
                <div className="flex justify-end mt-1">
                  <button
                    onClick={() => { setNewWarrantyDate(server.warrantyExpiryDate ?? ''); setShowWarrantyExtend(true) }}
                    className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] flex items-center gap-1 transition-colors"
                  >
                    <ChevronRight size={11} /> {server.warrantyExpiryDate ? 'Extend warranty' : 'Set warranty date'}
                  </button>
                </div>
              ) : (
                <div className="mt-2 flex items-center gap-2 flex-wrap">
                  <Input
                    label=""
                    type="date"
                    value={newWarrantyDate}
                    onChange={e => setNewWarrantyDate(e.target.value)}
                    className="flex-1 min-w-[160px]"
                  />
                  <div className="flex gap-2 items-end pb-0.5">
                    <Button size="sm"
                      onClick={() => warrantyExtendMutation.mutate()}
                      disabled={!newWarrantyDate || warrantyExtendMutation.isPending}
                    >
                      {warrantyExtendMutation.isPending ? 'Saving…' : 'Save'}
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => setShowWarrantyExtend(false)}>Cancel</Button>
                  </div>
                  {warrantyExtendMutation.isError && (
                    <p className="text-xs text-red-400 w-full">Failed to update warranty date</p>
                  )}
                </div>
              )}
              <InfoRow label="Supplier"            value={server.supplierName} />
            </Card>
          )}

          {/* Documents & Links tab */}
          {activeTab === 'documents' && (
            <Card>
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle>Documents &amp; Links</CardTitle>
                  <div className="flex gap-2">
                    <button onClick={openLinksForm}
                      className="flex items-center gap-1 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)]">
                      <Link2 size={12} /> Edit links
                    </button>
                    <button onClick={() => fileInputRef.current?.click()}
                      disabled={uploadMutation.isPending}
                      className="flex items-center gap-1 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)]">
                      <Upload size={12} /> {uploadMutation.isPending ? 'Uploading…' : 'Upload file'}
                    </button>
                    <input ref={fileInputRef} type="file" className="hidden" onChange={handleFileChange} />
                  </div>
                </div>
              </CardHeader>

              {showLinksForm && (
                <div className="space-y-3 mt-3 pt-3 border-t border-[var(--color-border)]/50">
                  <p className="text-xs text-[var(--color-text-muted)]">External links for this server</p>
                  <Input label="Warranty card URL" placeholder="https://…" value={links.warrantyCardUrl}
                    onChange={e => setLinks(l => ({ ...l, warrantyCardUrl: e.target.value }))} />
                  <Input label="Invoice URL" placeholder="https://…" value={links.invoiceUrl}
                    onChange={e => setLinks(l => ({ ...l, invoiceUrl: e.target.value }))} />
                  <Input label="Datasheet / product page URL" placeholder="https://…" value={links.datasheetUrl}
                    onChange={e => setLinks(l => ({ ...l, datasheetUrl: e.target.value }))} />
                  <Input label="Remote console URL (iDRAC / iLO)" placeholder="https://…" value={links.remoteConsoleUrl}
                    onChange={e => setLinks(l => ({ ...l, remoteConsoleUrl: e.target.value }))} />
                  <Input label="Monitoring URL (Zabbix / Grafana)" placeholder="https://…" value={links.monitoringUrl}
                    onChange={e => setLinks(l => ({ ...l, monitoringUrl: e.target.value }))} />
                  <div className="flex gap-2">
                    <Button size="sm" onClick={() => saveLinksMutation.mutate()} disabled={saveLinksMutation.isPending}>
                      {saveLinksMutation.isPending ? 'Saving…' : 'Save links'}
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => setShowLinksForm(false)}>Cancel</Button>
                  </div>
                  {saveLinksMutation.isError && <p className="text-xs text-red-400">Failed to save links</p>}
                </div>
              )}

              {!showLinksForm && (() => {
                const savedLinks = [
                  { label: 'Warranty card',  url: server.warrantyCardUrl },
                  { label: 'Invoice',        url: server.invoiceUrl },
                  { label: 'Datasheet',      url: server.datasheetUrl },
                  { label: 'Remote console', url: server.remoteConsoleUrl },
                  { label: 'Monitoring',     url: server.monitoringUrl },
                ].filter(l => l.url)
                return savedLinks.length > 0 ? (
                  <div className="mt-3 space-y-1.5">
                    {savedLinks.map(l => (
                      <a key={l.label} href={l.url!} target="_blank" rel="noopener noreferrer"
                        className="flex items-center gap-2 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] py-1">
                        <ExternalLink size={11} />
                        <span className="font-medium">{l.label}</span>
                        <span className="text-[var(--color-text-muted)] truncate">{l.url}</span>
                      </a>
                    ))}
                  </div>
                ) : null
              })()}

              {attachments && attachments.length > 0 && (
                <div className="mt-3 space-y-1.5 border-t border-[var(--color-border)]/50 pt-3">
                  {attachments.map(doc => (
                    <div key={doc.id} className="flex items-center gap-2 group">
                      <Paperclip size={11} className="text-[var(--color-text-muted)] shrink-0" />
                      <span className="flex-1 text-xs text-[var(--color-text)] truncate">{doc.originalName}</span>
                      <span className="text-[10px] text-[var(--color-text-muted)]">
                        {doc.sizeBytes != null ? `${(doc.sizeBytes / 1024).toFixed(0)} KB` : ''}
                      </span>
                      <button onClick={() => downloadServerDocument(id!, doc.id, doc.originalName)}
                        className="text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] opacity-0 group-hover:opacity-100 transition-opacity"
                        title="Download">
                        <Download size={12} />
                      </button>
                      <button onClick={() => deleteAttachmentMutation.mutate(doc.id)}
                        className="text-[var(--color-text-muted)] hover:text-red-400 opacity-0 group-hover:opacity-100 transition-opacity"
                        title="Delete">
                        <Trash2 size={12} />
                      </button>
                    </div>
                  ))}
                </div>
              )}

              {!attachments?.length && !server.warrantyCardUrl && !server.invoiceUrl && !server.datasheetUrl && !server.remoteConsoleUrl && !server.monitoringUrl && (
                <p className="text-xs text-[var(--color-text-muted)] mt-3">No documents or links yet.</p>
              )}
            </Card>
          )}

          {/* Delivery documents tab */}
          {activeTab === 'delivery' && (
            <Card>
              <CardHeader><CardTitle>Delivery documents</CardTitle></CardHeader>
              {!deliveryDocs?.length
                ? <p className="text-xs text-[var(--color-text-muted)] mt-3">No delivery documents recorded.</p>
                : deliveryDocs.map(doc => (
                  <div key={doc.id} className="flex items-start gap-3 py-2.5 border-b border-[var(--color-border)]/50 last:border-0">
                    <FileText size={14} className="text-[var(--color-text-muted)] mt-0.5 shrink-0" />
                    <div className="flex-1 min-w-0">
                      <div className="text-xs font-medium text-[var(--color-text)]">{doc.docType}</div>
                      {doc.description && <div className="text-[11px] text-[var(--color-text-muted)]">{doc.description}</div>}
                      <div className="text-[11px] text-[var(--color-text-muted)] mt-0.5">
                        {doc.uploadedBy ?? 'system'} · {new Date(doc.uploadedAt).toLocaleDateString()}
                      </div>
                    </div>
                    {doc.fileUrl && (
                      <a href={doc.fileUrl} target="_blank" rel="noopener noreferrer"
                        className="text-[var(--color-primary)] hover:text-[var(--color-primary-hover)]" title="Open">
                        <ExternalLink size={12} />
                      </a>
                    )}
                  </div>
                ))
              }
            </Card>
          )}

          {/* Hardware upgrade history tab */}
          {activeTab === 'upgrades' && (
            <Card>
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle>Hardware upgrade history</CardTitle>
                  <button onClick={() => setShowUpgradeForm(v => !v)}
                    className="flex items-center gap-1 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)]">
                    <Wrench size={12} /> Record upgrade
                  </button>
                </div>
              </CardHeader>

              {showUpgradeForm && (
                <div className="space-y-3 mt-3 pt-3 border-t border-[var(--color-border)]/50">
                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Change type *</label>
                      <select className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                        value={upgrade.changeType} onChange={e => setUpgrade(p => ({ ...p, changeType: e.target.value }))}>
                        <option value="UPGRADE">Upgrade</option>
                        <option value="REPAIR">Repair</option>
                        <option value="COMPONENT_REPLACED">Component replaced</option>
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Component *</label>
                      <select className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                        value={upgrade.component} onChange={e => setUpgrade(p => ({ ...p, component: e.target.value }))}>
                        {['RAM', 'DISK', 'CPU', 'GPU', 'PSU', 'OTHER'].map(c => <option key={c} value={c}>{c}</option>)}
                      </select>
                    </div>
                  </div>
                  <Input label="Old value" placeholder="e.g. 128 GB" value={upgrade.oldValue}
                    onChange={e => setUpgrade(p => ({ ...p, oldValue: e.target.value }))} />
                  <Input label="New value *" placeholder="e.g. 256 GB" value={upgrade.newValue}
                    onChange={e => setUpgrade(p => ({ ...p, newValue: e.target.value }))} />
                  <Input label="Cost (€)" type="number" placeholder="1200" value={upgrade.cost}
                    onChange={e => setUpgrade(p => ({ ...p, cost: e.target.value }))} />
                  <textarea className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
                    rows={2} placeholder="Notes (optional)"
                    value={upgrade.notes} onChange={e => setUpgrade(p => ({ ...p, notes: e.target.value }))} />
                  <div className="flex gap-2">
                    <Button size="sm" onClick={() => upgradeMutation.mutate()}
                      disabled={!upgrade.newValue || upgradeMutation.isPending}>
                      {upgradeMutation.isPending ? 'Saving…' : 'Save record'}
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => setShowUpgradeForm(false)}>Cancel</Button>
                  </div>
                  {upgradeMutation.isError && <p className="text-xs text-red-400">Failed to save upgrade record</p>}
                </div>
              )}

              <div className="space-y-0 mt-2">
                {!hardwareHistory?.length
                  ? <p className="text-xs text-[var(--color-text-muted)] mt-2">No hardware changes recorded.</p>
                  : hardwareHistory.map(h => (
                    <div key={h.id} className="flex items-start gap-3 py-2.5 border-b border-[var(--color-border)]/50 last:border-0">
                      <div className="w-1.5 h-1.5 rounded-full bg-[var(--color-primary)] mt-1.5 shrink-0" />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2 text-xs">
                          <span className="font-medium text-[var(--color-text)]">{h.component}</span>
                          <Badge variant="default">{h.changeType}</Badge>
                          {h.cost != null && <span className="text-[var(--color-text-muted)]">€{h.cost.toLocaleString()}</span>}
                        </div>
                        {(h.oldValue || h.newValue) && (
                          <div className="text-[11px] text-[var(--color-text-muted)] mt-0.5">
                            {h.oldValue && <span>{h.oldValue} → </span>}
                            <span className="text-[var(--color-text)]">{h.newValue}</span>
                          </div>
                        )}
                        {h.notes && <div className="text-[11px] text-[var(--color-text-muted)] mt-0.5">{h.notes}</div>}
                        <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5">
                          {h.performedBy ?? 'system'} · {new Date(h.performedAt).toLocaleDateString()}
                        </div>
                      </div>
                      <button
                        onClick={() => {
                          setUpgrade({ changeType: h.changeType, component: h.component, oldValue: h.oldValue ?? '', newValue: h.newValue ?? '', cost: h.cost != null ? String(h.cost) : '', notes: h.notes ?? '' })
                          setShowUpgradeForm(true)
                          window.scrollTo({ top: 0, behavior: 'smooth' })
                        }}
                        className="text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors p-1 rounded shrink-0"
                        title="Duplicate as new entry"
                      >
                        <Copy size={12} />
                      </button>
                    </div>
                  ))
                }
              </div>
            </Card>
          )}

          {/* Repairs tab */}
          {activeTab === 'repairs' && (
            <Card>
              <CardHeader>
                <CardTitle>Repair cost history</CardTitle>
              </CardHeader>

              <div className="space-y-3 mt-3 pt-3 border-t border-[var(--color-border)]/50">
                <div className="grid grid-cols-2 gap-3">
                  <Input label="Repair date *" type="date" value={repair.repairDate}
                    onChange={e => setRepair(p => ({ ...p, repairDate: e.target.value }))} />
                  <Input label="Amount (€) *" type="number" placeholder="850" value={repair.amount}
                    onChange={e => setRepair(p => ({ ...p, amount: e.target.value }))} />
                </div>
                <Input label="Description *" placeholder="Replace failed PSU" value={repair.description}
                  onChange={e => setRepair(p => ({ ...p, description: e.target.value }))} />
                <label className="flex items-center gap-2 text-xs text-[var(--color-text-muted)] cursor-pointer">
                  <input type="checkbox" className="rounded" checked={repair.underWarranty}
                    onChange={e => setRepair(p => ({ ...p, underWarranty: e.target.checked }))} />
                  Covered by warranty
                </label>
                <div className="flex gap-2">
                  <Button size="sm" onClick={() => repairMutation.mutate()}
                    disabled={!repair.repairDate || !repair.amount || !repair.description || repairMutation.isPending}>
                    {repairMutation.isPending ? 'Saving…' : 'Record repair cost'}
                  </Button>
                </div>
                {repairMutation.isError && <p className="text-xs text-red-400">Failed to record repair cost</p>}
              </div>

              <div className="space-y-0 mt-4">
                {!repairCosts?.length
                  ? <p className="text-xs text-[var(--color-text-muted)] mt-2">No repair costs recorded.</p>
                  : repairCosts.map(r => (
                    <div key={r.id} className="flex items-start gap-3 py-2.5 border-b border-[var(--color-border)]/50 last:border-0">
                      <div className="w-1.5 h-1.5 rounded-full bg-[var(--color-primary)] mt-1.5 shrink-0" />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2 text-xs flex-wrap">
                          <span className="font-medium text-[var(--color-text)]">€{Number(r.amount).toLocaleString()}</span>
                          <span className="text-[var(--color-text-muted)]">{r.description}</span>
                          {r.underWarranty && <Badge variant="success">warranty</Badge>}
                        </div>
                        <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5">
                          {new Date(r.repairDate).toLocaleDateString()} · {r.recordedByUsername ?? 'system'}
                        </div>
                      </div>
                    </div>
                  ))
                }
              </div>
            </Card>
          )}

          {/* Decommission tab */}
          {activeTab === 'decommission' && (
            <Card>
              <CardHeader>
                <CardTitle>
                  <span className="text-red-400">Decommission server</span>
                </CardTitle>
              </CardHeader>

              {server.status === 'DECOMMISSIONED' ? (
                <div>
                  <p className="text-xs text-[var(--color-text-muted)] mb-3">This server has been decommissioned.</p>
                  {decommHistory?.map(r => (
                    <div key={r.id} className="rounded-lg border border-[var(--color-border)] p-3 space-y-1 mb-3">
                      <div className="text-xs font-medium text-[var(--color-text)]">{r.reason}</div>
                      <div className="text-[11px] text-[var(--color-text-muted)]">
                        VMs: {r.vmDisposition} ({r.vmsAffected} affected) · by {r.decommissionedBy}
                        {r.mfaVerified && <Badge variant="success" className="ml-1">MFA</Badge>}
                      </div>
                      {r.notes && <div className="text-[11px] text-[var(--color-text-muted)]">{r.notes}</div>}
                      <div className="text-[10px] text-[var(--color-text-muted)]">{new Date(r.createdAt).toLocaleString()}</div>
                    </div>
                  ))}
                </div>
              ) : !['ACTIVE', 'SUSPENDED'].includes(server.status) ? (
                <p className="text-xs text-[var(--color-text-muted)] mt-2">
                  Server must be ACTIVE or SUSPENDED to decommission. Current status: {server.status}.
                </p>
              ) : (
                <div className="space-y-3 mt-2">
                  <div className="rounded-lg bg-red-500/10 border border-red-500/30 px-3 py-2 text-xs text-red-400">
                    Decommissioning is permanent and requires MFA verification. All VMs will be deleted or migrated.
                  </div>
                  <textarea
                    className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
                    rows={2} placeholder="Reason for decommission *"
                    value={decommission.reason}
                    onChange={e => setDecommission(p => ({ ...p, reason: e.target.value }))}
                  />
                  <div>
                    <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">VM disposition *</label>
                    <select
                      className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                      value={decommission.vmDisposition}
                      onChange={e => setDecommission(p => ({ ...p, vmDisposition: e.target.value }))}>
                      <option value="DELETED">Delete all VMs</option>
                      <option value="MIGRATED">Migrate VMs to another server</option>
                    </select>
                  </div>
                  {decommission.vmDisposition === 'MIGRATED' && (
                    <div>
                      <label className="block text-xs font-medium text-[var(--color-text-muted)] mb-1.5">Target server *</label>
                      <select className="w-full px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                        value={decommission.targetServerId}
                        onChange={e => setDecommission(p => ({ ...p, targetServerId: e.target.value }))}>
                        <option value="">— select target server —</option>
                        {activeServers?.content?.filter(s => s.id !== id).map(s => (
                          <option key={s.id} value={s.id}>{s.hostname} ({s.manufacturer} {s.model})</option>
                        ))}
                      </select>
                    </div>
                  )}
                  <textarea
                    className="w-full rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] px-3 py-2 text-xs text-[var(--color-text)] placeholder:text-[var(--color-text-muted)] outline-none focus:border-[var(--color-primary)] resize-none"
                    rows={2} placeholder="Additional notes (optional)"
                    value={decommission.notes}
                    onChange={e => setDecommission(p => ({ ...p, notes: e.target.value }))}
                  />
                  <Input label="MFA / TOTP code *" placeholder="6-digit code from authenticator app"
                    value={decommission.totpCode}
                    onChange={e => setDecommission(p => ({ ...p, totpCode: e.target.value }))} />
                  <Button
                    size="sm" className="w-full justify-center bg-red-600 hover:bg-red-700 border-red-600"
                    onClick={() => decommissionMutation.mutate()}
                    disabled={!decommission.reason || !decommission.totpCode || decommissionMutation.isPending ||
                      (decommission.vmDisposition === 'MIGRATED' && !decommission.targetServerId)}
                  >
                    {decommissionMutation.isPending ? 'Decommissioning…' : 'Confirm decommission'}
                  </Button>
                  {decommissionMutation.isError && (
                    <p className="text-xs text-red-400">
                      {(decommissionMutation.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed — check TOTP code'}
                    </p>
                  )}
                </div>
              )}
            </Card>
          )}
        </div>

        {/* Right sidebar: transitions + history */}
        <div className="space-y-4">
          {/* Allocated resources card */}
          {(() => {
            const activeVms = serverVms?.content.filter(v => v.status !== 'DELETED') ?? []
            const usedVcpu = activeVms.reduce((s, v) => s + Number(v.vcpuCount), 0)
            const usedRam  = activeVms.reduce((s, v) => s + Number(v.ramGb), 0)
            const usedDisk = activeVms.reduce((s, v) => s + Number(v.diskGb), 0)
            const totalVcpu = server.cpuCores ?? null
            const totalRam  = server.ramGb ?? null
            const totalDisk = server.totalDiskGb ?? null

            const bar = (label: string, used: number, total: number | null, unit: string) => {
              const pct = total ? Math.min(100, Math.round((used / total) * 100)) : null
              const color = pct != null && pct >= 90 ? 'bg-red-500' : pct != null && pct >= 70 ? 'bg-amber-400' : 'bg-[var(--color-primary)]'
              return (
                <div key={label}>
                  <div className="flex justify-between text-xs mb-1">
                    <span className="text-[var(--color-text-muted)]">{label}</span>
                    <span className="text-[var(--color-text)]">
                      {used}{unit}{total != null ? ` / ${total}${unit}` : ''}
                      {pct != null && <span className="text-[var(--color-text-muted)] ml-1">({pct}%)</span>}
                    </span>
                  </div>
                  {total != null && (
                    <div className="h-1.5 rounded-full bg-[var(--color-border)]">
                      <div className={`h-1.5 rounded-full ${color} transition-all`} style={{ width: `${pct}%` }} />
                    </div>
                  )}
                </div>
              )
            }

            return (
              <Card>
                <CardHeader>
                  <CardTitle>Allocated resources</CardTitle>
                  <p className="text-xs text-[var(--color-text-muted)] mt-0.5">{activeVms.length} active VM{activeVms.length !== 1 ? 's' : ''}</p>
                </CardHeader>
                <div className="space-y-3 mt-1">
                  {bar('vCPU', usedVcpu, totalVcpu, '')}
                  {bar('RAM', usedRam, totalRam, ' GB')}
                  {bar('Disk', usedDisk, totalDisk, ' GB')}
                </div>
              </Card>
            )
          })()}

          {events.filter(e => e !== 'DECOMMISSION').length > 0 && (
            <Card>
              <CardHeader><CardTitle>Trigger transition</CardTitle></CardHeader>
              <div className="space-y-3">
                <div className="flex flex-wrap gap-2">
                  {events.filter(e => e !== 'DECOMMISSION').map(ev => (
                    <button key={ev} onClick={() => setSelectedEvent(ev)}
                      className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
                        selectedEvent === ev
                          ? 'bg-[var(--color-primary)] border-[var(--color-primary)] text-white'
                          : 'border-[var(--color-border)] text-[var(--color-text-muted)] hover:border-[var(--color-primary)] hover:text-[var(--color-primary)]'
                      }`}>
                      {ev}
                    </button>
                  ))}
                </div>
                {renderEventForm()}
              </div>
            </Card>
          )}

          <Card>
            <CardHeader><CardTitle>Transition history</CardTitle></CardHeader>
            <div className="space-y-2 max-h-80 overflow-y-auto pr-1">
              {!transitions?.length
                ? <p className="text-xs text-[var(--color-text-muted)]">No transitions yet</p>
                : transitions.slice().reverse().map(t => (
                  <div key={t.id} className="flex items-start gap-2 py-2 border-b border-[var(--color-border)]/50 last:border-0">
                    <div className="w-1.5 h-1.5 rounded-full bg-[var(--color-primary)] mt-1.5 shrink-0" />
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5 text-xs">
                        <span className="text-[var(--color-text-muted)]">{t.fromStatus}</span>
                        <ChevronRight size={10} className="text-[var(--color-text-muted)]" />
                        <span className="font-medium text-[var(--color-text)]">{t.toStatus}</span>
                        {t.mfaVerified && <Badge variant="success">MFA</Badge>}
                      </div>
                      <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5">
                        {t.triggeredBy ?? 'system'} · {new Date(t.createdAt).toLocaleString()}
                      </div>
                      {t.notes && <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5 truncate">{t.notes}</div>}
                    </div>
                  </div>
                ))
              }
            </div>
          </Card>
        </div>
      </div>
    </div>
  )
}
