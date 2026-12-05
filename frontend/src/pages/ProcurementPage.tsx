import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Plus, ChevronDown, ChevronUp, Star, Package, ShoppingCart, Building2, FileDown, Upload, Copy } from 'lucide-react'
import {
  getSuppliers, createSupplier,
  getOffers, createOffer, markOfferPreferred, uploadOfferPdf, downloadOfferPdf,
  getOrders, createOrder, orderApproval, downloadOrderPdf,
  getRequests,
} from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { ExportButton } from '@/components/ui/ExportButton'
import { exportJson, exportCsv } from '@/lib/exportUtils'
import type { Supplier, Offer, PurchaseOrder, PurchaseOrderStatus, ResourceRequest } from '@/types'

// ── helpers ──────────────────────────────────────────────────────────────────

function fmt(n: number | null | undefined) {
  if (n == null) return '—'
  return `€${n.toLocaleString('en', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

type BadgeVariant = 'muted' | 'warning' | 'info' | 'success' | 'danger'

const ORDER_STATUS_VARIANT: Record<PurchaseOrderStatus, BadgeVariant> = {
  DRAFT:                    'warning',
  PENDING_DEPT_APPROVAL:    'warning',
  DEPT_APPROVED:            'info',
  PENDING_FINANCE_APPROVAL: 'warning',
  FINANCE_APPROVED:         'success',
  ORDERED:                  'success',
  DELIVERED:                'success',
  CANCELLED:                'danger',
}

const ORDER_ACTIONS: Record<string, { label: string; action: string; variant?: 'ghost' }[]> = {
  DRAFT:                    [{ label: 'Submit for dept approval', action: 'SUBMIT_FOR_DEPT' }],
  PENDING_DEPT_APPROVAL:    [{ label: 'Dept Approve', action: 'DEPT_APPROVE' }, { label: 'Dept Reject', action: 'DEPT_REJECT', variant: 'ghost' }],
  DEPT_APPROVED:            [{ label: 'Submit for finance', action: 'SUBMIT_FOR_FINANCE' }],
  PENDING_FINANCE_APPROVAL: [{ label: 'Finance Approve', action: 'FINANCE_APPROVE' }, { label: 'Finance Reject', action: 'FINANCE_REJECT', variant: 'ghost' }],
  FINANCE_APPROVED:         [{ label: 'Register as ordered', action: 'MARK_ORDERED' }],
}

// ── Tabs ──────────────────────────────────────────────────────────────────────

type Tab = 'suppliers' | 'offers' | 'orders'

function TabBar({ active, onChange, orderBadge = 0 }: { active: Tab; onChange: (t: Tab) => void; orderBadge?: number }) {
  const tabs: { key: Tab; label: string; icon: React.ReactNode; badge?: number }[] = [
    { key: 'suppliers', label: 'Suppliers',       icon: <Building2 size={14} /> },
    { key: 'offers',    label: 'Offers',           icon: <Package size={14} /> },
    { key: 'orders',    label: 'Purchase Orders',  icon: <ShoppingCart size={14} />, badge: orderBadge },
  ]
  return (
    <div className="flex gap-1 p-1 bg-[var(--color-surface-2)] rounded-lg w-fit">
      {tabs.map(t => (
        <button
          key={t.key}
          onClick={() => onChange(t.key)}
          className={`flex items-center gap-1.5 px-4 py-1.5 rounded-md text-sm font-medium transition-colors ${
            active === t.key
              ? 'bg-[var(--color-surface)] text-[var(--color-text)] shadow-sm'
              : 'text-[var(--color-text-muted)] hover:text-[var(--color-text)]'
          }`}
        >
          {t.icon} {t.label}
          {t.badge ? (
            <span className="text-[10px] font-bold leading-none px-1.5 py-0.5 rounded-full bg-amber-500/20 text-amber-400 border border-amber-500/30">
              {t.badge}
            </span>
          ) : null}
        </button>
      ))}
    </div>
  )
}

// ── Suppliers tab ─────────────────────────────────────────────────────────────

function SuppliersTab() {
  const qc = useQueryClient()
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({ name: '', contactName: '', email: '', phone: '', address: '', website: '', notes: '' })

  const { data: suppliers = [], isLoading, error } = useQuery({ queryKey: ['suppliers'], queryFn: getSuppliers })

  const create = useMutation({
    mutationFn: () => createSupplier(Object.fromEntries(Object.entries(form).filter(([, v]) => v))),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['suppliers'] })
      setShowForm(false)
      setForm({ name: '', contactName: '', email: '', phone: '', address: '', website: '', notes: '' })
    },
  })

  if (isLoading) return <PageLoader />
  if (error && (error as { response?: { status?: number } })?.response?.status !== 403)
    return <ErrorMessage message="Failed to load suppliers" />

  return (
    <div className="space-y-4">
      <div className="flex justify-end gap-2">
        <ExportButton
          onExportJson={() => exportJson('suppliers.json', suppliers)}
          onExportCsv={() => exportCsv('suppliers.csv',
            ['name','contactName','email','phone','address','website'],
            suppliers.map(s => [s.name, s.contactName ?? '', s.email ?? '', s.phone ?? '', s.address ?? '', s.website ?? ''])
          )}
        />
        <Button size="sm" onClick={() => setShowForm(s => !s)}><Plus size={13} /> Add supplier</Button>
      </div>

      {showForm && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <CardTitle>New supplier</CardTitle>
              <button
                onClick={() => setForm({ name: 'TechSupply Ltd.', contactName: 'Ivan Petrov', email: 'ivan@techsupply.bg', phone: '+359 2 123 4567', address: 'Sofia, Bulgaria', website: 'https://techsupply.bg', notes: 'Preferred hardware supplier.' })}
                className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
              >Prefill demo data</button>
            </div>
          </CardHeader>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Input label="Name *" value={form.name} required onChange={e => setForm(f => ({ ...f, name: e.target.value }))} placeholder="TechSupply Ltd." />
            <Input label="Contact name" value={form.contactName} onChange={e => setForm(f => ({ ...f, contactName: e.target.value }))} placeholder="John Smith" />
            <Input label="Email" type="email" value={form.email} onChange={e => setForm(f => ({ ...f, email: e.target.value }))} placeholder="sales@example.com" />
            <Input label="Phone" value={form.phone} onChange={e => setForm(f => ({ ...f, phone: e.target.value }))} placeholder="+359 2 123 4567" />
            <Input label="Address" value={form.address} onChange={e => setForm(f => ({ ...f, address: e.target.value }))} placeholder="1 Main St, Sofia" />
            <Input label="Website" value={form.website} onChange={e => setForm(f => ({ ...f, website: e.target.value }))} placeholder="https://example.com" />
          </div>
          <div className="flex gap-2 mt-4">
            <Button onClick={() => create.mutate()} disabled={!form.name || create.isPending}>
              {create.isPending ? 'Saving…' : 'Save supplier'}
            </Button>
            <Button variant="ghost" onClick={() => setShowForm(false)}>Cancel</Button>
          </div>
          {create.isError && <p className="text-xs text-red-400 mt-2">Failed to create supplier</p>}
        </Card>
      )}

      <Card padding="none">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-[var(--color-border)]">
                {['Name', 'Contact', 'Email', 'Phone', 'Status'].map(h => (
                  <th key={h} className="px-5 py-3 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {suppliers.length === 0 ? (
                <tr><td colSpan={5} className="px-5 py-10 text-center text-[var(--color-text-muted)]">No suppliers yet</td></tr>
              ) : suppliers.map((s: Supplier) => (
                <tr key={s.id} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)] transition-colors">
                  <td className="px-5 py-3 font-medium text-[var(--color-text)]">{s.name}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.contactName ?? '—'}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.email ?? '—'}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.phone ?? '—'}</td>
                  <td className="px-5 py-3"><Badge variant={s.active ? 'success' : 'muted'}>{s.active ? 'Active' : 'Inactive'}</Badge></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}

// ── Offers tab ────────────────────────────────────────────────────────────────

function OffersTab() {
  const qc = useQueryClient()
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({
    resourceRequestId: '', supplierId: '', productName: '', manufacturer: '',
    model: '', specs: '', unitPriceExclVat: '', vatRate: '',
    deliveryPhase: '', phaseDescription: '', offerValidUntil: '',
    offerPdfUrl: '', productUrl: '', notes: '',
  })

  const { data: offers = [], isLoading, error } = useQuery({ queryKey: ['offers'], queryFn: () => getOffers() })
  const { data: suppliers = [] } = useQuery({ queryKey: ['suppliers'], queryFn: getSuppliers })
  const { data: requests = [] } = useQuery({ queryKey: ['requests'], queryFn: getRequests, throwOnError: false })

  const create = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = {
        supplierId: parseInt(form.supplierId),
        productName: form.productName,
        unitPriceExclVat: parseFloat(form.unitPriceExclVat),
      }
      if (form.resourceRequestId) payload.resourceRequestId = form.resourceRequestId
      if (form.manufacturer) payload.manufacturer = form.manufacturer
      if (form.model) payload.model = form.model
      if (form.specs) payload.specs = form.specs
      if (form.vatRate) payload.vatRate = parseFloat(form.vatRate)
      if (form.deliveryPhase) payload.deliveryPhase = parseInt(form.deliveryPhase)
      if (form.phaseDescription) payload.phaseDescription = form.phaseDescription
      if (form.offerValidUntil) payload.offerValidUntil = form.offerValidUntil
      if (form.offerPdfUrl) payload.offerPdfUrl = form.offerPdfUrl
      if (form.productUrl) payload.productUrl = form.productUrl
      if (form.notes) payload.notes = form.notes
      return createOffer(payload)
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['offers'] })
      setShowForm(false)
      setForm({ resourceRequestId: '', supplierId: '', productName: '', manufacturer: '', model: '', specs: '', unitPriceExclVat: '', vatRate: '', deliveryPhase: '', phaseDescription: '', offerValidUntil: '', offerPdfUrl: '', productUrl: '', notes: '' })
    },
  })

  const prefer = useMutation({
    mutationFn: (id: number) => markOfferPreferred(id),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['offers'] }),
  })

  if (isLoading) return <PageLoader />
  if (error && (error as { response?: { status?: number } })?.response?.status !== 403)
    return <ErrorMessage message="Failed to load offers" />

  return (
    <div className="space-y-4">
      <div className="flex justify-end gap-2">
        <ExportButton
          onExportJson={() => exportJson('offers.json', offers)}
          onExportCsv={() => exportCsv('offers.csv',
            ['productName','supplierName','unitPriceExclVat','vatRate','manufacturer','model','deliveryPhase','offerValidUntil'],
            offers.map(o => [o.productName, o.supplierName ?? '', o.unitPriceExclVat ?? '', o.vatRate ?? '', o.manufacturer ?? '', o.model ?? '', o.deliveryPhase ?? '', o.offerValidUntil ?? ''])
          )}
        />
        <Button size="sm" onClick={() => setShowForm(s => !s)}><Plus size={13} /> Add offer</Button>
      </div>

      {showForm && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <CardTitle>New offer</CardTitle>
              <button
                onClick={() => setForm(prev => ({ ...prev, productName: 'Dell PowerEdge R750', manufacturer: 'Dell', model: 'R750 2U Rack Server', specs: '2× Xeon Gold 6338, 256GB RAM, 4× 1.92TB NVMe', unitPriceExclVat: '28000', vatRate: '20', deliveryPhase: '30', offerValidUntil: '2027-03-31', notes: 'Standard 3-year warranty included.' }))}
                className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
              >Prefill demo data</button>
            </div>
          </CardHeader>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="flex flex-col gap-1.5">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Supplier *</label>
              <select
                className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={form.supplierId}
                onChange={e => setForm(f => ({ ...f, supplierId: e.target.value }))}
              >
                <option value="">Select supplier…</option>
                {suppliers.map((s: Supplier) => <option key={s.id} value={s.id}>{s.name}</option>)}
              </select>
            </div>
            <Input label="Product name *" value={form.productName} required onChange={e => setForm(f => ({ ...f, productName: e.target.value }))} placeholder="Dell PowerEdge R750" />
            <Input label="Unit price excl. VAT (€) *" type="number" value={form.unitPriceExclVat} required onChange={e => setForm(f => ({ ...f, unitPriceExclVat: e.target.value }))} placeholder="45000" />
            <Input label="VAT rate (%)" type="number" value={form.vatRate} onChange={e => setForm(f => ({ ...f, vatRate: e.target.value }))} placeholder="20" />
            <Input label="Manufacturer" value={form.manufacturer} onChange={e => setForm(f => ({ ...f, manufacturer: e.target.value }))} placeholder="Dell" />
            <Input label="Model" value={form.model} onChange={e => setForm(f => ({ ...f, model: e.target.value }))} placeholder="R750" />
            <Input label="Offer valid until" type="date" value={form.offerValidUntil} onChange={e => setForm(f => ({ ...f, offerValidUntil: e.target.value }))} />
            <Input label="Specs" value={form.specs} onChange={e => setForm(f => ({ ...f, specs: e.target.value }))} placeholder="2× Xeon, 256GB RAM…" />
            <Input label="Product URL" value={form.productUrl} onChange={e => setForm(f => ({ ...f, productUrl: e.target.value }))} placeholder="https://…" />
            <div className="flex flex-col gap-1.5 sm:col-span-2">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Linked resource request (optional)</label>
              <select
                className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={form.resourceRequestId}
                onChange={e => setForm(f => ({ ...f, resourceRequestId: e.target.value }))}
              >
                <option value="">None</option>
                {requests.map(r => (
                  <option key={r.id} value={r.id}>
                    {r.purpose} — {r.requesterUsername} ({r.status})
                  </option>
                ))}
              </select>
            </div>
          </div>
          <div className="flex gap-2 mt-4">
            <Button onClick={() => create.mutate()} disabled={!form.supplierId || !form.productName || !form.unitPriceExclVat || create.isPending}>
              {create.isPending ? 'Saving…' : 'Save offer'}
            </Button>
            <Button variant="ghost" onClick={() => setShowForm(false)}>Cancel</Button>
          </div>
          {create.isError && (
            <p className="text-xs text-red-400 mt-2">
              {(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to create offer'}
            </p>
          )}
        </Card>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {offers.length === 0 ? (
          <p className="text-sm text-[var(--color-text-muted)] col-span-3">No offers yet</p>
        ) : offers.map((o: Offer) => (
          <OfferCard key={o.id} offer={o} onPrefer={() => prefer.mutate(o.id)} preferPending={prefer.isPending} onRefresh={() => qc.invalidateQueries({ queryKey: ['offers'] })} />
        ))}
      </div>
    </div>
  )
}

// ── Offer card ────────────────────────────────────────────────────────────────

function OfferCard({ offer: o, onPrefer, preferPending, onRefresh }: {
  offer: Offer; onPrefer: () => void; preferPending: boolean; onRefresh: () => void
}) {
  const [uploading, setUploading] = useState(false)
  const [uploadError, setUploadError] = useState('')

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    setUploading(true); setUploadError('')
    try {
      await uploadOfferPdf(o.id, file)
      onRefresh()
    } catch {
      setUploadError('Upload failed')
    } finally {
      setUploading(false)
      e.target.value = ''
    }
  }

  return (
    <Card>
      <div className="flex items-start justify-between gap-2 mb-3">
        <div className="font-medium text-sm text-[var(--color-text)]">{o.productName}</div>
        <div className="flex gap-1 shrink-0">
          {o.preferred && <Badge variant="success"><Star size={9} /> Preferred</Badge>}
          {o.offerExpired && <Badge variant="danger">Expired</Badge>}
        </div>
      </div>
      <div className="space-y-1 text-xs text-[var(--color-text-muted)]">
        <div className="flex justify-between"><span>Supplier</span><span className="text-[var(--color-text)]">{o.supplierName ?? '—'}</span></div>
        <div className="flex justify-between"><span>Unit price</span><span className="text-[var(--color-text)] font-medium">{fmt(o.unitPriceExclVat)}</span></div>
        {o.totalPriceInclVat != null && (
          <div className="flex justify-between"><span>Incl. VAT</span><span className="text-[var(--color-text)]">{fmt(o.totalPriceInclVat)}</span></div>
        )}
        {o.manufacturer && <div className="flex justify-between"><span>Manufacturer</span><span className="text-[var(--color-text)]">{o.manufacturer} {o.model}</span></div>}
        {o.offerValidUntil && <div className="flex justify-between"><span>Valid until</span><span className="text-[var(--color-text)]">{o.offerValidUntil}</span></div>}
      </div>
      <div className="flex gap-2 mt-3 flex-wrap">
        {!o.preferred && !o.offerExpired && (
          <Button size="sm" variant="secondary" onClick={onPrefer} disabled={preferPending}>
            <Star size={11} /> Mark preferred
          </Button>
        )}
        {o.offerPdfUrl ? (
          <Button size="sm" variant="secondary" onClick={() => downloadOfferPdf(o.id)}>
            <FileDown size={11} /> Download PDF
          </Button>
        ) : (
          <label className="cursor-pointer">
            <input type="file" accept=".pdf" className="hidden" onChange={handleFileChange} disabled={uploading} />
            <span className={`inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-medium border border-[var(--color-border)] text-[var(--color-text-muted)] hover:border-[var(--color-primary)] hover:text-[var(--color-primary)] transition-colors ${uploading ? 'opacity-50 pointer-events-none' : ''}`}>
              <Upload size={11} /> {uploading ? 'Uploading…' : 'Attach PDF'}
            </span>
          </label>
        )}
      </div>
      {uploadError && <p className="text-xs text-red-400 mt-1">{uploadError}</p>}
    </Card>
  )
}

// ── Purchase Orders tab ───────────────────────────────────────────────────────

function OrderRow({ order, onDuplicate }: { order: PurchaseOrder; onDuplicate: (o: PurchaseOrder) => void }) {
  const qc = useQueryClient()
  const [expanded, setExpanded] = useState(false)
  const [reason, setReason] = useState('')
  const [totpCode, setTotpCode] = useState('')

  const needsTotp = order.status === 'PENDING_FINANCE_APPROVAL'

  const approve = useMutation({
    mutationFn: (action: string) => orderApproval(order.id, action, reason || undefined, totpCode || undefined),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['orders'] }); setReason(''); setTotpCode('') },
  })

  const actions = ORDER_ACTIONS[order.status] ?? []

  return (
    <div className={`border-b border-[var(--color-border)]/50 last:border-0 ${order.status === 'DRAFT' ? 'border-l-2 border-l-amber-500' : ''}`}>
      <div
        className="flex items-center gap-4 px-5 py-3 hover:bg-[var(--color-surface-2)] cursor-pointer transition-colors"
        onClick={() => setExpanded(e => !e)}
      >
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="text-sm font-medium text-[var(--color-text)]">
              {order.orderReference ?? order.id.slice(0, 8)}
            </span>
            <Badge variant={ORDER_STATUS_VARIANT[order.status]}>{order.status.replace(/_/g, ' ')}</Badge>
          </div>
          <div className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {order.selectedSupplierName ?? '—'} · {order.selectedOfferProductName ?? '—'}
          </div>
        </div>
        <div className="text-sm font-semibold text-[var(--color-text)] shrink-0">{fmt(order.totalPriceExclVat)}</div>
        <div className="text-xs text-[var(--color-text-muted)] shrink-0 hidden sm:block">
          {new Date(order.createdAt).toLocaleDateString()}
        </div>
        <div className="text-[var(--color-text-muted)]">
          {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
        </div>
      </div>

      {expanded && (
        <div className="px-5 pb-4 bg-[var(--color-surface-2)]/30 border-t border-[var(--color-border)]/30" onClick={e => e.stopPropagation()}>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 mt-4 text-xs">
            {[
              ['Budget line', order.budgetLine],
              ['Expected delivery', order.expectedDeliveryDate],
              ['Created by', order.createdByUsername],
              ['Rationale', order.selectionRationale],
            ].map(([label, value]) => (
              <div key={label as string}>
                <span className="text-[var(--color-text-muted)]">{label}</span>
                <div className="font-medium text-[var(--color-text)] mt-0.5">{value ?? '—'}</div>
              </div>
            ))}
          </div>

          {actions.length > 0 && (
            <div className="mt-4 pt-4 border-t border-[var(--color-border)]/30">
              <div className="mb-2">
                <label className="text-xs font-medium text-[var(--color-text-muted)]">Reason (optional)</label>
                <input
                  className="mt-1 w-full px-3 py-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                  placeholder="Add a reason or comment…"
                  value={reason}
                  onChange={e => setReason(e.target.value)}
                />
              </div>
              {needsTotp && (
                <div className="mb-3">
                  <label className="text-xs font-medium text-[var(--color-text-muted)]">
                    MFA code <span className="text-amber-400">(required for Finance Approve)</span>
                  </label>
                  <input
                    className="mt-1 w-40 px-3 py-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-xs text-[var(--color-text)] outline-none focus:border-[var(--color-primary)] font-mono tracking-widest"
                    placeholder="000000"
                    maxLength={6}
                    value={totpCode}
                    onChange={e => setTotpCode(e.target.value.replace(/\D/g, ''))}
                  />
                </div>
              )}
              <div className="flex gap-2 flex-wrap">
                {actions.map(a => (
                  <Button
                    key={a.action}
                    size="sm"
                    variant={a.variant ?? 'primary'}
                    onClick={() => approve.mutate(a.action)}
                    disabled={approve.isPending}
                  >
                    {a.label}
                  </Button>
                ))}
              </div>
              {approve.isError && <p className="text-xs text-red-400 mt-1">{(approve.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Action failed'}</p>}
            </div>
          )}
          {(['FINANCE_APPROVED', 'ORDERED', 'DELIVERED'] as PurchaseOrderStatus[]).includes(order.status) && (
            <div className="mt-3">
              <Button size="sm" variant="secondary" onClick={() => downloadOrderPdf(order.id)}>
                <FileDown size={14} className="mr-1" /> Download PDF
              </Button>
            </div>
          )}
          <div className="mt-3 pt-3 border-t border-[var(--color-border)]/30">
            <button
              onClick={() => onDuplicate(order)}
              className="text-xs text-[var(--color-text-muted)] hover:text-[var(--color-primary)] transition-colors flex items-center gap-1"
            >
              <Copy size={11} /> Duplicate as new order
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

function OrdersTab() {
  const qc = useQueryClient()
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({
    resourceRequestId: '', selectedOfferId: '', selectionRationale: '',
    expectedDeliveryDate: '', totalPriceExclVat: '', budgetLine: '', orderReference: '', notes: '',
  })

  const handleDuplicateOrder = (order: PurchaseOrder) => {
    setForm({
      resourceRequestId: order.resourceRequestId ?? '',
      selectedOfferId: order.selectedOfferId != null ? String(order.selectedOfferId) : '',
      selectionRationale: order.selectionRationale ?? '',
      expectedDeliveryDate: order.expectedDeliveryDate ?? '',
      totalPriceExclVat: order.totalPriceExclVat != null ? String(order.totalPriceExclVat) : '',
      budgetLine: order.budgetLine ?? '',
      orderReference: '',
      notes: order.notes ?? '',
    })
    setShowForm(true)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const { data: orders = [], isLoading, error } = useQuery({ queryKey: ['orders'], queryFn: getOrders })
  const { data: offers = [] } = useQuery({ queryKey: ['offers'], queryFn: () => getOffers() })
  const { data: requests = [] } = useQuery({ queryKey: ['requests'], queryFn: getRequests })

  const create = useMutation({
    mutationFn: () => {
      const payload: Record<string, unknown> = {
        resourceRequestId: form.resourceRequestId,
        selectedOfferId: parseInt(form.selectedOfferId),
      }
      if (form.selectionRationale) payload.selectionRationale = form.selectionRationale
      if (form.expectedDeliveryDate) payload.expectedDeliveryDate = form.expectedDeliveryDate
      if (form.totalPriceExclVat) payload.totalPriceExclVat = parseFloat(form.totalPriceExclVat)
      if (form.budgetLine) payload.budgetLine = form.budgetLine
      if (form.orderReference) payload.orderReference = form.orderReference
      if (form.notes) payload.notes = form.notes
      return createOrder(payload)
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['orders'] })
      setShowForm(false)
      setForm({ resourceRequestId: '', selectedOfferId: '', selectionRationale: '', expectedDeliveryDate: '', totalPriceExclVat: '', budgetLine: '', orderReference: '', notes: '' })
    },
  })

  if (isLoading) return <PageLoader />
  if (error && (error as { response?: { status?: number } })?.response?.status !== 403)
    return <ErrorMessage message="Failed to load purchase orders" />

  return (
    <div className="space-y-4">
      <div className="flex justify-end gap-2">
        <ExportButton
          onExportJson={() => exportJson('orders.json', orders)}
          onExportCsv={() => exportCsv('orders.csv',
            ['status','selectedSupplierName','selectedOfferProductName','totalPriceExclVat','expectedDeliveryDate','orderReference','budgetLine'],
            orders.map(o => [o.status, o.selectedSupplierName ?? '', o.selectedOfferProductName ?? '', o.totalPriceExclVat ?? '', o.expectedDeliveryDate ?? '', o.orderReference ?? '', o.budgetLine ?? ''])
          )}
        />
        <Button size="sm" onClick={() => setShowForm(s => !s)}><Plus size={13} /> New order</Button>
      </div>

      {showForm && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <CardTitle>New purchase order</CardTitle>
              <button
                onClick={() => setForm(prev => ({ ...prev, selectionRationale: 'Best price-to-performance ratio; meets all specs from the approved request.', expectedDeliveryDate: '2027-02-15', totalPriceExclVat: '28000', budgetLine: 'IT Infrastructure 2027', orderReference: `PO-2027-${String(Math.floor(Math.random() * 900) + 100)}`, notes: 'Urgent — required before Q1 deadline.' }))}
                className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
              >Prefill demo data</button>
            </div>
          </CardHeader>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="flex flex-col gap-1.5 sm:col-span-2">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Linked resource request *</label>
              <select
                className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={form.resourceRequestId}
                required
                onChange={e => setForm(f => ({ ...f, resourceRequestId: e.target.value }))}
              >
                <option value="">Select request…</option>
                {(requests as ResourceRequest[]).map(r => (
                  <option key={r.id} value={r.id}>
                    {r.purpose} — {r.requesterUsername} ({r.status})
                  </option>
                ))}
              </select>
            </div>
            <div className="flex flex-col gap-1.5">
              <label className="text-xs font-medium text-[var(--color-text-muted)]">Selected offer *</label>
              <select
                className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface-2)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
                value={form.selectedOfferId}
                onChange={e => setForm(f => ({ ...f, selectedOfferId: e.target.value }))}
              >
                <option value="">Select offer…</option>
                {offers.map((o: Offer) => (
                  <option key={o.id} value={o.id}>
                    {o.productName} — {o.supplierName} — {fmt(o.unitPriceExclVat)}
                  </option>
                ))}
              </select>
            </div>
            <Input label="Order reference" value={form.orderReference} onChange={e => setForm(f => ({ ...f, orderReference: e.target.value }))} placeholder="PO-2024-001" />
            <Input label="Budget line" value={form.budgetLine} onChange={e => setForm(f => ({ ...f, budgetLine: e.target.value }))} placeholder="IT Infrastructure 2024" />
            <Input label="Total price excl. VAT (€)" type="number" value={form.totalPriceExclVat} onChange={e => setForm(f => ({ ...f, totalPriceExclVat: e.target.value }))} placeholder="45000" />
            <Input label="Expected delivery" type="date" value={form.expectedDeliveryDate} onChange={e => setForm(f => ({ ...f, expectedDeliveryDate: e.target.value }))} />
            <Input label="Selection rationale" value={form.selectionRationale} onChange={e => setForm(f => ({ ...f, selectionRationale: e.target.value }))} placeholder="Best price/performance ratio" />
          </div>
          <div className="flex gap-2 mt-4">
            <Button onClick={() => create.mutate()} disabled={!form.resourceRequestId || !form.selectedOfferId || create.isPending}>
              {create.isPending ? 'Creating…' : 'Create order'}
            </Button>
            <Button variant="ghost" onClick={() => setShowForm(false)}>Cancel</Button>
          </div>
          {create.isError && <p className="text-xs text-red-400 mt-2">{(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to create order'}</p>}
        </Card>
      )}

      {(() => {
        const draftCount = orders.filter((o: PurchaseOrder) => o.status === 'DRAFT').length
        return draftCount > 0 ? (
          <div className="flex items-center gap-3 px-4 py-3 rounded-lg bg-amber-500/10 border border-amber-500/30 text-sm text-amber-400">
            <ShoppingCart size={15} className="shrink-0" />
            <span>
              <span className="font-semibold">{draftCount} draft order{draftCount > 1 ? 's' : ''}</span>
              {' '}awaiting submission — expand {draftCount > 1 ? 'them' : 'it'} to submit for department approval.
            </span>
          </div>
        ) : null
      })()}

      <Card padding="none">
        <div className="px-5 py-4 border-b border-[var(--color-border)] flex items-center gap-3">
          <ShoppingCart size={15} className="text-[var(--color-text-muted)]" />
          <CardTitle>Purchase orders</CardTitle>
          <Badge variant="muted">{orders.length}</Badge>
        </div>
        {orders.length === 0
          ? <p className="px-5 py-10 text-center text-sm text-[var(--color-text-muted)]">No purchase orders yet</p>
          : orders.map((o: PurchaseOrder) => <OrderRow key={o.id} order={o} onDuplicate={handleDuplicateOrder} />)
        }
      </Card>
    </div>
  )
}

// ── Main page ─────────────────────────────────────────────────────────────────

export default function ProcurementPage() {
  const [tab, setTab] = useState<Tab>('suppliers')

  const { data: orders = [] } = useQuery({ queryKey: ['orders'], queryFn: getOrders, throwOnError: false })
  const draftOrderCount = (orders as PurchaseOrder[]).filter(o => o.status === 'DRAFT').length

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-lg font-bold text-[var(--color-text)]">Procurement</h1>
        <p className="text-xs text-[var(--color-text-muted)] mt-0.5">Manage suppliers, offers, and purchase orders</p>
      </div>

      <TabBar active={tab} onChange={setTab} orderBadge={draftOrderCount} />

      {tab === 'suppliers' && <SuppliersTab />}
      {tab === 'offers'    && <OffersTab />}
      {tab === 'orders'    && <OrdersTab />}
    </div>
  )
}
