import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Users, Plus, Shield, CheckCircle, XCircle, ChevronDown, ChevronUp } from 'lucide-react'
import {
  getUsers, getRoles, createUser, updateUserRoles, activateUser, deactivateUser,
} from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { PageLoader, ErrorMessage } from '@/components/ui/Feedback'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { ExportButton } from '@/components/ui/ExportButton'
import { exportJson, exportCsv } from '@/lib/exportUtils'
import type { UserSummaryDto } from '@/types'

const ROLE_DESCRIPTIONS: Record<string, string> = {
  SYSTEM_ADMIN:      'Full system access',
  IT_ADMIN:          'Server and VM management',
  WAREHOUSE:         'Delivery, installation, maintenance',
  PROCUREMENT_SPEC:  'Procurement and ordering',
  FINANCIAL_MANAGER: 'Financial approvals',
  HEAD_OF_DEPT:      'Department approvals and views',
  AUDITOR:           'Read-only audit access',
  RESOURCE_REQUESTER:'Submit resource requests',
  VM_USER:           'Access own VMs only',
  RESEARCHER:        'Research resource access',
  STUDENT:           'Student resource access',
  TEACHER:           'Teacher resource access',
}

function RoleChip({ role }: { role: string }) {
  const colors: Record<string, string> = {
    SYSTEM_ADMIN:      'bg-red-900/40 text-red-300 border-red-800',
    IT_ADMIN:          'bg-indigo-900/40 text-indigo-300 border-indigo-800',
    WAREHOUSE:         'bg-amber-900/40 text-amber-300 border-amber-800',
    PROCUREMENT_SPEC:  'bg-blue-900/40 text-blue-300 border-blue-800',
    FINANCIAL_MANAGER: 'bg-green-900/40 text-green-300 border-green-800',
    HEAD_OF_DEPT:      'bg-purple-900/40 text-purple-300 border-purple-800',
    AUDITOR:           'bg-slate-700/60 text-slate-300 border-slate-600',
  }
  const cls = colors[role] ?? 'bg-[var(--color-surface-2)] text-[var(--color-text-muted)] border-[var(--color-border)]'
  return (
    <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-xs font-medium border ${cls}`}>
      <Shield size={9} /> {role.replace(/_/g, ' ')}
    </span>
  )
}

function RoleSelector({ selected, all, onChange }: {
  selected: string[]; all: string[]; onChange: (r: string[]) => void
}) {
  const toggle = (role: string) => {
    onChange(selected.includes(role) ? selected.filter(r => r !== role) : [...selected, role])
  }
  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 mt-2">
      {all.map(role => (
        <label key={role} className={`flex items-start gap-3 p-3 rounded-lg border cursor-pointer transition-colors ${
          selected.includes(role)
            ? 'border-[var(--color-primary)] bg-indigo-900/20'
            : 'border-[var(--color-border)] hover:border-[var(--color-primary)]/50'
        }`}>
          <input
            type="checkbox"
            className="mt-0.5 accent-indigo-500"
            checked={selected.includes(role)}
            onChange={() => toggle(role)}
          />
          <div>
            <div className="text-xs font-medium text-[var(--color-text)]">{role.replace(/_/g, ' ')}</div>
            {ROLE_DESCRIPTIONS[role] && (
              <div className="text-[10px] text-[var(--color-text-muted)] mt-0.5">{ROLE_DESCRIPTIONS[role]}</div>
            )}
          </div>
        </label>
      ))}
    </div>
  )
}

function UserRow({ user, allRoles }: { user: UserSummaryDto; allRoles: string[] }) {
  const qc = useQueryClient()
  const [expanded, setExpanded] = useState(false)
  const [editingRoles, setEditingRoles] = useState(false)
  const [selectedRoles, setSelectedRoles] = useState<string[]>(user.roles)

  const saveRoles = useMutation({
    mutationFn: () => updateUserRoles(user.id, selectedRoles),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['users'] }); setEditingRoles(false) },
  })

  const toggleActive = useMutation({
    mutationFn: () => user.active ? deactivateUser(user.id) : activateUser(user.id),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['users'] }),
  })

  return (
    <div className="border-b border-[var(--color-border)]/50 last:border-0">
      {/* Row header */}
      <div
        className="flex items-center gap-4 px-5 py-4 hover:bg-[var(--color-surface-2)] cursor-pointer transition-colors"
        onClick={() => { setExpanded(e => !e); setEditingRoles(false) }}
      >
        {/* Avatar */}
        <div className="w-8 h-8 rounded-full bg-[var(--color-primary)]/20 flex items-center justify-center shrink-0">
          <span className="text-xs font-bold text-[var(--color-primary)]">
            {user.username[0].toUpperCase()}
          </span>
        </div>

        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="text-sm font-medium text-[var(--color-text)]">{user.username}</span>
            {!user.active && <Badge variant="danger">Inactive</Badge>}
            {user.mfaEnabled && <Badge variant="success">MFA</Badge>}
          </div>
          <div className="text-xs text-[var(--color-text-muted)] mt-0.5">{user.email}</div>
        </div>

        <div className="hidden sm:flex flex-wrap gap-1 max-w-xs justify-end">
          {user.roles.map(r => <RoleChip key={r} role={r} />)}
          {user.roles.length === 0 && (
            <span className="text-xs text-[var(--color-text-muted)]">No roles</span>
          )}
        </div>

        <div className="text-[var(--color-text-muted)]">
          {expanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
        </div>
      </div>

      {/* Expanded panel */}
      {expanded && (
        <div className="px-5 pb-5 bg-[var(--color-surface-2)]/30 border-t border-[var(--color-border)]/30">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 mt-4 text-xs">
            <div>
              <span className="text-[var(--color-text-muted)]">Full name</span>
              <div className="font-medium text-[var(--color-text)] mt-0.5">{user.fullName ?? '—'}</div>
            </div>
            <div>
              <span className="text-[var(--color-text-muted)]">Department</span>
              <div className="font-medium text-[var(--color-text)] mt-0.5">{user.department ?? '—'}</div>
            </div>
            <div>
              <span className="text-[var(--color-text-muted)]">Last login</span>
              <div className="font-medium text-[var(--color-text)] mt-0.5">
                {user.lastLoginAt ? new Date(user.lastLoginAt).toLocaleString() : 'Never'}
              </div>
            </div>
          </div>

          {/* Roles section */}
          <div className="mt-4">
            <div className="flex items-center justify-between mb-2">
              <span className="text-xs font-medium text-[var(--color-text)]">Assigned roles</span>
              {!editingRoles && (
                <Button size="sm" variant="secondary" onClick={e => { e.stopPropagation(); setEditingRoles(true); setSelectedRoles(user.roles) }}>
                  Edit roles
                </Button>
              )}
            </div>

            {!editingRoles && (
              <div className="flex flex-wrap gap-1.5">
                {user.roles.length > 0
                  ? user.roles.map(r => <RoleChip key={r} role={r} />)
                  : <span className="text-xs text-[var(--color-text-muted)]">No roles assigned</span>
                }
              </div>
            )}

            {editingRoles && (
              <div onClick={e => e.stopPropagation()}>
                <RoleSelector selected={selectedRoles} all={allRoles} onChange={setSelectedRoles} />
                <div className="flex gap-2 mt-3">
                  <Button size="sm" onClick={() => saveRoles.mutate()} disabled={saveRoles.isPending}>
                    {saveRoles.isPending ? 'Saving…' : 'Save roles'}
                  </Button>
                  <Button size="sm" variant="ghost" onClick={() => setEditingRoles(false)}>Cancel</Button>
                </div>
                {saveRoles.isError && <p className="text-xs text-red-400 mt-1">Failed to update roles</p>}
              </div>
            )}
          </div>

          {/* Activate / deactivate */}
          <div className="mt-4 pt-4 border-t border-[var(--color-border)]/30 flex gap-2" onClick={e => e.stopPropagation()}>
            <Button
              size="sm"
              variant={user.active ? 'ghost' : 'secondary'}
              onClick={() => toggleActive.mutate()}
              disabled={toggleActive.isPending}
            >
              {user.active
                ? <><XCircle size={12} /> Deactivate</>
                : <><CheckCircle size={12} /> Activate</>
              }
            </Button>
          </div>
        </div>
      )}
    </div>
  )
}

const EMPTY_FORM = { username: '', email: '', password: '', fullName: '', department: '' }

export default function UsersPage() {
  const qc = useQueryClient()
  const [showCreate, setShowCreate] = useState(false)
  const [form, setForm] = useState(EMPTY_FORM)
  const [newUserRoles, setNewUserRoles] = useState<string[]>([])

  const { data: users, isLoading, error } = useQuery({
    queryKey: ['users'],
    queryFn: getUsers,
  })

  const { data: allRoles = [] } = useQuery({
    queryKey: ['roles'],
    queryFn: getRoles,
  })

  const create = useMutation({
    mutationFn: () => createUser({ ...form, roles: newUserRoles }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['users'] })
      setShowCreate(false)
      setForm(EMPTY_FORM)
      setNewUserRoles([])
    },
  })

  if (isLoading) return <PageLoader />
  if (error) return <ErrorMessage message="Failed to load users" />

  const active = users?.filter(u => u.active).length ?? 0
  const inactive = (users?.length ?? 0) - active

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-lg font-bold text-[var(--color-text)]">User Management</h1>
          <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
            {users?.length ?? 0} users · {active} active · {inactive} inactive
          </p>
        </div>
        <div className="flex items-center gap-2">
          <ExportButton
            onExportJson={() => exportJson('users.json', users ?? [])}
            onExportCsv={() => exportCsv('users.csv',
              ['username','email','fullName','department','active','roles'],
              (users ?? []).map(u => [u.username, u.email, u.fullName ?? '', u.department ?? '', u.active, (u.roles ?? []).join(';')])
            )}
          />
          <Button size="sm" onClick={() => setShowCreate(s => !s)}>
            <Plus size={13} /> New user
          </Button>
        </div>
      </div>

      {/* Create user form */}
      {showCreate && (
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between">
              <CardTitle>Create new user</CardTitle>
              <button
                onClick={() => setForm({ username: `user.demo${Math.floor(Math.random() * 90) + 10}`, email: `demo${Math.floor(Math.random() * 90) + 10}@company.bg`, password: 'Demo@12345', fullName: 'Demo User', department: 'Research & Development' })}
                className="text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] border border-[var(--color-primary)]/30 hover:border-[var(--color-primary)]/60 px-2 py-1 rounded transition-colors"
              >Prefill demo data</button>
            </div>
          </CardHeader>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Input label="Username" value={form.username} required
              onChange={e => setForm(f => ({ ...f, username: e.target.value }))} placeholder="jsmith" />
            <Input label="Email" type="email" value={form.email} required
              onChange={e => setForm(f => ({ ...f, email: e.target.value }))} placeholder="j.smith@example.com" />
            <Input label="Password" type="password" value={form.password} required
              onChange={e => setForm(f => ({ ...f, password: e.target.value }))} placeholder="Min. 8 characters" />
            <Input label="Full name" value={form.fullName}
              onChange={e => setForm(f => ({ ...f, fullName: e.target.value }))} placeholder="John Smith" />
            <Input label="Department" value={form.department}
              onChange={e => setForm(f => ({ ...f, department: e.target.value }))} placeholder="IT Department" />
          </div>

          <div className="mt-4">
            <div className="text-xs font-medium text-[var(--color-text)] mb-1">Assign roles</div>
            <p className="text-xs text-[var(--color-text-muted)] mb-2">
              Select one or more roles. Each role grants a specific set of permissions.
            </p>
            <RoleSelector selected={newUserRoles} all={allRoles} onChange={setNewUserRoles} />
          </div>

          <div className="flex gap-2 mt-5">
            <Button
              onClick={() => create.mutate()}
              disabled={!form.username || !form.email || !form.password || create.isPending}
            >
              {create.isPending ? 'Creating…' : 'Create user'}
            </Button>
            <Button variant="ghost" onClick={() => { setShowCreate(false); setForm(EMPTY_FORM); setNewUserRoles([]) }}>
              Cancel
            </Button>
          </div>
          {create.isError && (
            <p className="text-xs text-red-400 mt-2">
              {(create.error as { response?: { data?: { message?: string } } })?.response?.data?.message ?? 'Failed to create user'}
            </p>
          )}
        </Card>
      )}

      {/* User list */}
      <Card padding="none">
        <div className="px-5 py-4 border-b border-[var(--color-border)] flex items-center gap-3">
          <Users size={16} className="text-[var(--color-text-muted)]" />
          <CardTitle>All users</CardTitle>
          <Badge variant="muted">{users?.length ?? 0}</Badge>
        </div>
        {users?.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-32 text-[var(--color-text-muted)]">
            <p className="text-sm">No users yet</p>
          </div>
        ) : (
          users?.map(u => <UserRow key={u.id} user={u} allRoles={allRoles} />)
        )}
      </Card>
    </div>
  )
}
