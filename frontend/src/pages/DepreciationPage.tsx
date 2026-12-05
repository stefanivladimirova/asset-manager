import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { TrendingDown, AlertTriangle } from 'lucide-react'
import { getServers, getDepreciationReport, getFleetDepreciationSummary } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer,
} from 'recharts'

function fmt(n: number | null | undefined) {
  if (n == null) return '—'
  return `€${n.toLocaleString('en', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

export default function DepreciationPage() {
  const [selectedId, setSelectedId] = useState<string>('')

  const { data: serversPage } = useQuery({
    queryKey: ['servers', '', 0],
    queryFn: () => getServers({ size: 100 }),
  })

  const { data: fleet } = useQuery({
    queryKey: ['fleet-depreciation'],
    queryFn: getFleetDepreciationSummary,
  })

  const { data: detail, isLoading, error } = useQuery({
    queryKey: ['depreciation', selectedId],
    queryFn: () => getDepreciationReport(selectedId),
    enabled: !!selectedId,
  })

  const servers = serversPage?.content.filter(s =>
    s.status !== 'DECOMMISSIONED' && s.status !== 'REQUESTED'
  ) ?? []

  const s = detail?.summary
  const schedule = detail?.schedule ?? []

  // Build chart data: yearly aggregation
  const yearlyData = schedule.reduce<Record<number, { bookValue: number; accumulated: number }>>((acc, row) => {
    if (row.month === 12 || schedule.indexOf(row) === schedule.length - 1) {
      acc[row.year] = { bookValue: row.bookValueAtEnd, accumulated: row.accumulatedDepreciation }
    }
    return acc
  }, {})
  const chartData = Object.entries(yearlyData).map(([year, v]) => ({ year, ...v }))

  return (
    <div className="space-y-5">
      <h1 className="text-lg font-bold text-[var(--color-text)]">Depreciation</h1>

      {/* Fleet summary KPI cards */}
      {fleet && (
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
          {[
            { label: 'Total Asset Value',          value: fmt(fleet.totalOriginalValue) },
            { label: 'Current Book Value',         value: fmt(fleet.totalCurrentBookValue) },
            { label: 'Accumulated Depreciation',   value: fmt(fleet.totalAccumulatedDepreciation) },
            { label: 'Annual Depreciation',        value: fmt(fleet.totalAnnualDepreciation) },
          ].map(({ label, value }) => (
            <Card key={label}>
              <div className="text-xs text-[var(--color-text-muted)] mb-1">{label}</div>
              <div className="text-xl font-bold text-[var(--color-text)]">{value}</div>
            </Card>
          ))}
        </div>
      )}

      <div className="flex items-center justify-between">
        <span className="text-sm font-medium text-[var(--color-text-muted)]">Per-server report</span>
        <select
          className="px-3 py-2 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-sm text-[var(--color-text)] outline-none focus:border-[var(--color-primary)]"
          value={selectedId}
          onChange={e => setSelectedId(e.target.value)}
        >
          <option value="">Select a server…</option>
          {servers.map(sv => (
            <option key={sv.id} value={sv.id}>{sv.hostname} {sv.inventoryNumber ? `(${sv.inventoryNumber})` : ''}</option>
          ))}
        </select>
      </div>

      {!selectedId && (
        <div className="flex flex-col items-center justify-center h-64 text-[var(--color-text-muted)]">
          <TrendingDown size={40} className="mb-3 opacity-30" />
          <p className="text-sm">Select a server to view its depreciation report</p>
        </div>
      )}

      {selectedId && isLoading && <PageLoader />}
      {selectedId && error && <ErrorMessage message="Failed to load depreciation report" />}

      {s && (
        <>
          {/* Summary tiles */}
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
            {[
              { label: 'Purchase price',       value: fmt(s.purchasePriceExclVat) },
              { label: 'Current book value',   value: fmt(s.currentBookValue) },
              { label: 'Accumulated depreciation', value: fmt(s.accumulatedDepreciation) },
              { label: 'Annual depreciation',  value: fmt(s.annualDepreciation) },
            ].map(({ label, value }) => (
              <Card key={label}>
                <div className="text-xs text-[var(--color-text-muted)] mb-1">{label}</div>
                <div className="text-xl font-bold text-[var(--color-text)]">{value}</div>
              </Card>
            ))}
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
            {/* Info */}
            <Card>
              <CardHeader><CardTitle>Details</CardTitle></CardHeader>
              <div className="space-y-2.5 text-xs">
                {[
                  ['Purchase date',    s.purchaseDate ?? '—'],
                  ['Useful life',      s.usefulLifeYears ? `${s.usefulLifeYears} years` : '—'],
                  ['Depreciated',      `${s.percentDepreciated.toFixed(1)}%`],
                  ['Fully depreciated on', s.fullyDepreciatedOn ?? '—'],
                  ['Days in service',  s.daysInService.toString()],
                  ['Monthly power',    fmt(s.monthlyPowerCost)],
                  ['Total power cost', fmt(s.totalPowerCostToDate)],
                  ['Total repair costs', fmt(s.totalRepairCostsToDate)],
                  [s.totalRepairCostsToDate && s.totalRepairCostsToDate > 0 ? 'Total TCO (incl. repairs)' : 'Total TCO', fmt(s.totalCostOfOwnershipToDate)],
                ].map(([label, value]) => (
                  <div key={label} className="flex justify-between gap-4 border-b border-[var(--color-border)]/40 pb-2 last:border-0">
                    <span className="text-[var(--color-text-muted)]">{label}</span>
                    <span className="font-medium text-[var(--color-text)]">{value}</span>
                  </div>
                ))}
              </div>
              {s.fullyDepreciated && (
                <div className="mt-4 flex items-center gap-2 text-xs text-amber-400 bg-amber-900/20 border border-amber-800 rounded-lg px-3 py-2">
                  <AlertTriangle size={12} /> Fully depreciated — consider replacement
                </div>
              )}
            </Card>

            {/* Chart */}
            <div className="lg:col-span-2">
              <Card className="h-full">
                <CardHeader><CardTitle>Book value over time</CardTitle></CardHeader>
                {chartData.length > 0 ? (
                  <ResponsiveContainer width="100%" height={200}>
                    <AreaChart data={chartData}>
                      <defs>
                        <linearGradient id="bookGrad" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="#6366f1" stopOpacity={0.3} />
                          <stop offset="95%" stopColor="#6366f1" stopOpacity={0} />
                        </linearGradient>
                      </defs>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--color-border)" />
                      <XAxis dataKey="year" tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }} />
                      <YAxis tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }}
                        tickFormatter={v => `€${(v / 1000).toFixed(0)}k`} />
                      <Tooltip
                        contentStyle={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)', borderRadius: 8 }}
                        formatter={(v: unknown) => fmt(v as number)}
                      />
                      <Area type="monotone" dataKey="bookValue" stroke="#6366f1" fill="url(#bookGrad)" strokeWidth={2} name="Book value" />
                    </AreaChart>
                  </ResponsiveContainer>
                ) : (
                  <p className="text-xs text-[var(--color-text-muted)]">No schedule data</p>
                )}
              </Card>
            </div>
          </div>

          {/* Monthly schedule (first 24 rows) */}
          <Card padding="none">
            <div className="px-5 py-4 border-b border-[var(--color-border)] flex items-center justify-between">
              <CardTitle>Monthly depreciation schedule</CardTitle>
              <Badge variant="muted">{schedule.length} months</Badge>
            </div>
            <div className="overflow-x-auto max-h-72 overflow-y-auto">
              <table className="w-full text-xs">
                <thead className="sticky top-0 bg-[var(--color-surface)]">
                  <tr className="border-b border-[var(--color-border)]">
                    {['Period', 'Depreciation', 'Accumulated', 'Book value'].map(h => (
                      <th key={h} className="px-5 py-2.5 text-left font-medium text-[var(--color-text-muted)]">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {schedule.map((row, i) => (
                    <tr key={i} className="border-b border-[var(--color-border)]/40 hover:bg-[var(--color-surface-2)] transition-colors">
                      <td className="px-5 py-2 text-[var(--color-text-muted)]">{row.year}-{String(row.month).padStart(2, '0')}</td>
                      <td className="px-5 py-2 text-[var(--color-text)]">{fmt(row.depreciation)}</td>
                      <td className="px-5 py-2 text-[var(--color-text-muted)]">{fmt(row.accumulatedDepreciation)}</td>
                      <td className="px-5 py-2 font-medium" style={{ color: row.bookValueAtEnd === 0 ? 'var(--color-danger)' : 'var(--color-text)' }}>
                        {fmt(row.bookValueAtEnd)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>
        </>
      )}
    </div>
  )
}
