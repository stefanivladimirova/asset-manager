import { useQuery } from '@tanstack/react-query'
import { Server, Cpu, AlertTriangle, Activity, RefreshCw } from 'lucide-react'
import { getFleetMonitor, refreshMetrics } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { ServerStatusBadge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { useQueryClient } from '@tanstack/react-query'
import {
  BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip,
  ResponsiveContainer, Cell,
} from 'recharts'

function StatTile({
  label, value, sub, icon: Icon, accent = 'primary',
}: {
  label: string; value: string | number; sub?: string
  icon: React.ElementType; accent?: string
}) {
  const accents: Record<string, string> = {
    primary: 'text-indigo-400 bg-indigo-500/10',
    success: 'text-emerald-400 bg-emerald-500/10',
    warning: 'text-amber-400 bg-amber-500/10',
    danger:  'text-red-400 bg-red-500/10',
  }
  return (
    <Card className="flex items-center gap-4">
      <div className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 ${accents[accent]}`}>
        <Icon size={18} />
      </div>
      <div>
        <div className="text-2xl font-bold text-[var(--color-text)] leading-none">{value}</div>
        <div className="text-xs text-[var(--color-text-muted)] mt-1">{label}</div>
        {sub && <div className="text-xs text-[var(--color-text-muted)] opacity-70">{sub}</div>}
      </div>
    </Card>
  )
}

function MetricBar({ label, value }: { label: string; value: number | null }) {
  const pct = value ?? 0
  const color = pct > 80 ? '#ef4444' : pct > 60 ? '#f59e0b' : '#10b981'
  return (
    <div>
      <div className="flex justify-between text-xs mb-1.5">
        <span className="text-[var(--color-text-muted)]">{label}</span>
        <span className="font-medium" style={{ color }}>{value != null ? `${pct.toFixed(1)}%` : '—'}</span>
      </div>
      <div className="h-1.5 rounded-full bg-[var(--color-surface-2)] overflow-hidden">
        <div className="h-full rounded-full transition-all" style={{ width: `${pct}%`, backgroundColor: color }} />
      </div>
    </div>
  )
}

export default function DashboardPage() {
  const qc = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['fleet-monitor'],
    queryFn: getFleetMonitor,
    refetchInterval: 60_000,
  })

  const handleRefresh = async () => {
    await refreshMetrics()
    qc.invalidateQueries({ queryKey: ['fleet-monitor'] })
  }

  if (isLoading) return <PageLoader />
  if (error || !data) return <ErrorMessage message="Failed to load monitoring data" />

  const chartData = data.servers.map(s => ({
    name: s.hostname.length > 12 ? s.hostname.slice(0, 12) + '…' : s.hostname,
    CPU: s.avgCpuPct ?? 0,
    RAM: s.avgRamPct ?? 0,
    Disk: s.avgDiskPct ?? 0,
    vms: s.activeVms,
  }))

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">Fleet Overview</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            Updated {new Date(data.generatedAt).toLocaleTimeString()}
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={handleRefresh}>
          <RefreshCw size={13} /> Refresh metrics
        </Button>
      </div>

      {/* Stat tiles */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <StatTile label="Total servers"  value={data.totalServers}   icon={Server}       accent="primary" />
        <StatTile label="Active servers" value={data.activeServers}  icon={Activity}     accent="success" />
        <StatTile label="Active VMs"     value={data.activeVms}      icon={Cpu}          accent="primary"
          sub={`${data.suspendedVms} suspended`} />
        <StatTile label="No metrics"     value={data.vmsWithNoMetrics} icon={AlertTriangle} accent="warning"
          sub="VMs awaiting snapshot" />
      </div>

      {/* Fleet avg metrics */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <Card>
          <CardHeader><CardTitle>Fleet average utilisation</CardTitle></CardHeader>
          <div className="space-y-4">
            <MetricBar label="CPU" value={data.fleetAvgCpuPct} />
            <MetricBar label="RAM" value={data.fleetAvgRamPct} />
            <MetricBar label="Disk" value={data.fleetAvgDiskPct} />
          </div>
        </Card>

        <Card>
          <CardHeader><CardTitle>Server status</CardTitle></CardHeader>
          <div className="space-y-2">
            {[
              { label: 'Active',      count: data.activeServers,          color: 'bg-emerald-500' },
              { label: 'Maintenance', count: data.serversInMaintenance,   color: 'bg-amber-500' },
              { label: 'Suspended',   count: data.suspendedServers,       color: 'bg-orange-500' },
              { label: 'Other',       count: data.totalServers - data.activeServers - data.serversInMaintenance - data.suspendedServers, color: 'bg-slate-500' },
            ].map(({ label, count, color }) => (
              <div key={label} className="flex items-center gap-3">
                <div className={`w-2 h-2 rounded-full ${color}`} />
                <span className="text-xs text-[var(--color-text-muted)] flex-1">{label}</span>
                <span className="text-xs font-semibold text-[var(--color-text)]">{count}</span>
              </div>
            ))}
          </div>
        </Card>
      </div>

      {/* Per-server chart */}
      {chartData.length > 0 && (
        <Card>
          <CardHeader><CardTitle>CPU usage per server</CardTitle></CardHeader>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={chartData} barSize={12}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--color-border)" />
              <XAxis dataKey="name" tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }} />
              <YAxis domain={[0, 100]} tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }} unit="%" />
              <Tooltip
                contentStyle={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)', borderRadius: 8 }}
                labelStyle={{ color: 'var(--color-text)', fontSize: 12 }}
                itemStyle={{ color: 'var(--color-text-muted)', fontSize: 11 }}
              />
              <Bar dataKey="CPU" radius={[3, 3, 0, 0]}>
                {chartData.map((entry) => (
                  <Cell
                    key={entry.name}
                    fill={entry.CPU > 80 ? '#ef4444' : entry.CPU > 60 ? '#f59e0b' : '#6366f1'}
                  />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </Card>
      )}

      {/* Server table */}
      <Card padding="none">
        <div className="px-5 py-4 border-b border-[var(--color-border)]">
          <CardTitle>All servers</CardTitle>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-[var(--color-border)]">
                {['Hostname', 'Status', 'Location', 'VMs', 'Avg CPU', 'Avg RAM'].map(h => (
                  <th key={h} className="px-5 py-3 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data.servers.map(s => (
                <tr key={s.serverId} className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)] transition-colors">
                  <td className="px-5 py-3 font-medium text-[var(--color-text)]">{s.hostname}</td>
                  <td className="px-5 py-3"><ServerStatusBadge status={s.status} /></td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.locationBuilding ?? '—'} {s.locationRoom ?? ''}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.activeVms} active / {s.totalVms} total</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.avgCpuPct != null ? `${s.avgCpuPct.toFixed(1)}%` : '—'}</td>
                  <td className="px-5 py-3 text-[var(--color-text-muted)]">{s.avgRamPct != null ? `${s.avgRamPct.toFixed(1)}%` : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}
