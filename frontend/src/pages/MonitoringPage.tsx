import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { RefreshCw, ChevronDown, ChevronUp } from 'lucide-react'
import { getFleetMonitor, refreshMetrics } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { ServerStatusBadge, VmStatusBadge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import {
  RadialBarChart, RadialBar, ResponsiveContainer, Tooltip,
  LineChart, Line, XAxis, YAxis, CartesianGrid,
} from 'recharts'
import type { ServerMonitor } from '@/types'

function GaugeCard({ label, value, color }: { label: string; value: number | null; color: string }) {
  const pct = value ?? 0
  const data = [{ value: pct, fill: color }, { value: 100 - pct, fill: 'var(--color-surface-2)' }]
  return (
    <div className="flex flex-col items-center gap-1">
      <ResponsiveContainer width={80} height={80}>
        <RadialBarChart innerRadius={28} outerRadius={38} data={data} startAngle={90} endAngle={-270} barSize={8}>
          <RadialBar dataKey="value" cornerRadius={4} />
        </RadialBarChart>
      </ResponsiveContainer>
      <div className="text-sm font-bold" style={{ color }}>{value != null ? `${pct.toFixed(0)}%` : '—'}</div>
      <div className="text-xs text-[var(--color-text-muted)]">{label}</div>
    </div>
  )
}

function ServerRow({ server }: { server: ServerMonitor }) {
  const [expanded, setExpanded] = useState(false)
  return (
    <>
      <tr className="border-b border-[var(--color-border)]/50 hover:bg-[var(--color-surface-2)] transition-colors cursor-pointer"
        onClick={() => setExpanded(e => !e)}>
        <td className="px-5 py-3 font-medium text-[var(--color-text)]">{server.hostname}</td>
        <td className="px-5 py-3"><ServerStatusBadge status={server.status} /></td>
        <td className="px-5 py-3 text-[var(--color-text-muted)]">{server.activeVms} / {server.totalVms}</td>
        <td className="px-5 py-3 text-[var(--color-text-muted)]">{server.avgCpuPct != null ? `${server.avgCpuPct.toFixed(1)}%` : '—'}</td>
        <td className="px-5 py-3 text-[var(--color-text-muted)]">{server.avgRamPct != null ? `${server.avgRamPct.toFixed(1)}%` : '—'}</td>
        <td className="px-5 py-3 text-[var(--color-text-muted)]">{server.avgDiskPct != null ? `${server.avgDiskPct.toFixed(1)}%` : '—'}</td>
        <td className="px-5 py-3 text-[var(--color-text-muted)]">
          {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
        </td>
      </tr>
      {expanded && server.vms.map(vm => (
        <tr key={vm.vmId} className="bg-[var(--color-surface-2)]/50 border-b border-[var(--color-border)]/30">
          <td className="px-5 py-2 pl-10 text-xs text-[var(--color-text-muted)]">↳ {vm.vmName}</td>
          <td className="px-5 py-2"><VmStatusBadge status={vm.status} /></td>
          <td className="px-5 py-2 text-xs text-[var(--color-text-muted)]">{vm.assignedUser ?? vm.assignedProject ?? '—'}</td>
          <td className="px-5 py-2 text-xs text-[var(--color-text-muted)]">{vm.cpuUsagePct != null ? `${vm.cpuUsagePct.toFixed(1)}%` : '—'}</td>
          <td className="px-5 py-2 text-xs text-[var(--color-text-muted)]">{vm.ramUsagePct != null ? `${vm.ramUsagePct.toFixed(1)}%` : '—'}</td>
          <td className="px-5 py-2 text-xs text-[var(--color-text-muted)]">{vm.diskUsagePct != null ? `${vm.diskUsagePct.toFixed(1)}%` : '—'}</td>
          <td />
        </tr>
      ))}
    </>
  )
}

export default function MonitoringPage() {
  const qc = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['fleet-monitor'],
    queryFn: getFleetMonitor,
    refetchInterval: 30_000,
  })

  const refresh = useMutation({
    mutationFn: refreshMetrics,
    onSuccess: () => qc.invalidateQueries({ queryKey: ['fleet-monitor'] }),
  })

  if (isLoading) return <PageLoader />
  if (error || !data) return <ErrorMessage message="Failed to load monitoring data" />

  const fleetChart = data.servers
    .filter(s => s.avgCpuPct != null)
    .map(s => ({ name: s.hostname, CPU: s.avgCpuPct, RAM: s.avgRamPct, Disk: s.avgDiskPct }))

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">Monitoring</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            Simulated metrics · refreshed {new Date(data.generatedAt).toLocaleTimeString()}
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={() => refresh.mutate()} disabled={refresh.isPending}>
          <RefreshCw size={13} className={refresh.isPending ? 'animate-spin' : ''} />
          {refresh.isPending ? 'Refreshing…' : 'Refresh'}
        </Button>
      </div>

      {/* Fleet gauges */}
      <Card>
        <CardHeader><CardTitle>Fleet average utilisation</CardTitle></CardHeader>
        <div className="flex justify-around py-2">
          <GaugeCard label="CPU"  value={data.fleetAvgCpuPct}  color="#6366f1" />
          <GaugeCard label="RAM"  value={data.fleetAvgRamPct}  color="#10b981" />
          <GaugeCard label="Disk" value={data.fleetAvgDiskPct} color="#f59e0b" />
        </div>
      </Card>

      {/* Line chart across servers */}
      {fleetChart.length > 0 && (
        <Card>
          <CardHeader><CardTitle>CPU / RAM by server</CardTitle></CardHeader>
          <ResponsiveContainer width="100%" height={200}>
            <LineChart data={fleetChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="var(--color-border)" />
              <XAxis dataKey="name" tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }} />
              <YAxis domain={[0, 100]} tick={{ fill: 'var(--color-text-muted)', fontSize: 11 }} unit="%" />
              <Tooltip
                contentStyle={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)', borderRadius: 8 }}
                labelStyle={{ color: 'var(--color-text)', fontSize: 12 }}
              />
              <Line type="monotone" dataKey="CPU"  stroke="#6366f1" strokeWidth={2} dot={false} />
              <Line type="monotone" dataKey="RAM"  stroke="#10b981" strokeWidth={2} dot={false} />
              <Line type="monotone" dataKey="Disk" stroke="#f59e0b" strokeWidth={2} dot={false} />
            </LineChart>
          </ResponsiveContainer>
        </Card>
      )}

      {/* Server breakdown */}
      <Card padding="none">
        <div className="px-5 py-4 border-b border-[var(--color-border)]">
          <CardTitle>Server breakdown <span className="text-[var(--color-text-muted)] font-normal">— click row to expand VMs</span></CardTitle>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-[var(--color-border)]">
                {['Hostname', 'Status', 'VMs (active/total)', 'Avg CPU', 'Avg RAM', 'Avg Disk', ''].map(h => (
                  <th key={h} className="px-5 py-3 text-left text-xs font-medium text-[var(--color-text-muted)]">{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data.servers.map(s => <ServerRow key={s.serverId} server={s} />)}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}
