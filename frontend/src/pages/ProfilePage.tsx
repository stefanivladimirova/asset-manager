import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Shield, ShieldCheck, ShieldOff, KeyRound, User } from 'lucide-react'
import { getMe, getMfaSetup, confirmEnableMfa, confirmDisableMfa } from '@/lib/queries'
import { Card, CardHeader, CardTitle } from '@/components/ui/Card'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'

type MfaStep = 'idle' | 'setup' | 'confirm-enable' | 'confirm-disable'

export default function ProfilePage() {
  const qc = useQueryClient()
  const [mfaStep, setMfaStep] = useState<MfaStep>('idle')
  const [totpCode, setTotpCode] = useState('')

  const { data: me, isLoading, isError } = useQuery({
    queryKey: ['me'],
    queryFn: getMe,
  })

  const setupQuery = useQuery({
    queryKey: ['mfa-setup'],
    queryFn: getMfaSetup,
    enabled: mfaStep === 'setup' || mfaStep === 'confirm-enable',
    staleTime: Infinity,
  })

  const enableMutation = useMutation({
    mutationFn: () => confirmEnableMfa(totpCode),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['me'] })
      qc.removeQueries({ queryKey: ['mfa-setup'] })
      setMfaStep('idle')
      setTotpCode('')
    },
  })

  const disableMutation = useMutation({
    mutationFn: () => confirmDisableMfa(totpCode),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['me'] })
      setMfaStep('idle')
      setTotpCode('')
    },
  })

  const handleStartEnable = () => {
    setTotpCode('')
    setMfaStep('setup')
  }

  const handleStartDisable = () => {
    setTotpCode('')
    setMfaStep('confirm-disable')
  }

  const handleCancel = () => {
    setMfaStep('idle')
    setTotpCode('')
    qc.removeQueries({ queryKey: ['mfa-setup'] })
  }

  if (isLoading) {
    return (
      <div className="flex items-center justify-center h-48 text-[var(--color-text-muted)]">
        <p className="text-sm">Loading profile…</p>
      </div>
    )
  }

  if (isError || !me) {
    return (
      <div className="flex items-center justify-center h-48 text-[var(--color-text-muted)]">
        <p className="text-sm">Could not load profile. Try refreshing the page.</p>
      </div>
    )
  }

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-lg font-bold text-[var(--color-text)]">My Profile</h1>
        <p className="text-xs text-[var(--color-text-muted)] mt-0.5">Account information and security settings</p>
      </div>

      {/* Profile info */}
      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <User size={15} className="text-[var(--color-text-muted)]" />
            <CardTitle>Profile information</CardTitle>
          </div>
        </CardHeader>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 mt-2">
          {[
            ['Username', me.username],
            ['Email', me.email],
            ['Full name', me.fullName ?? '—'],
            ['Department', me.department ?? '—'],
          ].map(([label, value]) => (
            <div key={label}>
              <div className="text-xs text-[var(--color-text-muted)] mb-0.5">{label}</div>
              <div className="text-sm font-medium text-[var(--color-text)]">{value}</div>
            </div>
          ))}
        </div>
      </Card>

      {/* Account Security */}
      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <Shield size={15} className="text-[var(--color-text-muted)]" />
            <CardTitle>Account security</CardTitle>
          </div>
        </CardHeader>

        {/* MFA status row */}
        <div className="flex items-center justify-between py-3 border-b border-[var(--color-border)]/50">
          <div className="flex items-center gap-3">
            {me.mfaEnabled
              ? <ShieldCheck size={20} className="text-green-400 shrink-0" />
              : <ShieldOff size={20} className="text-[var(--color-text-muted)] shrink-0" />}
            <div>
              <div className="text-sm font-medium text-[var(--color-text)] flex items-center gap-2">
                Two-factor authentication
                {me.mfaEnabled
                  ? <Badge variant="success">Enabled</Badge>
                  : <Badge variant="muted">Disabled</Badge>}
              </div>
              <p className="text-xs text-[var(--color-text-muted)] mt-0.5">
                {me.mfaEnabled
                  ? 'Your account is protected with TOTP (Google Authenticator, Authy, etc.)'
                  : 'Add an extra layer of security with an authenticator app'}
              </p>
            </div>
          </div>
          {mfaStep === 'idle' && (
            me.mfaEnabled
              ? <Button size="sm" variant="ghost" onClick={handleStartDisable}>Disable</Button>
              : <Button size="sm" onClick={handleStartEnable}>Enable MFA</Button>
          )}
        </div>

        {/* Enable flow: show QR */}
        {(mfaStep === 'setup' || mfaStep === 'confirm-enable') && (
          <div className="mt-4 space-y-4">
            <div className="rounded-lg bg-[var(--color-surface-2)] border border-[var(--color-border)]/50 p-4 space-y-3">
              <div className="flex items-center gap-2 text-xs font-semibold text-[var(--color-text)]">
                <KeyRound size={13} />
                Step 1 — Scan this QR code with your authenticator app
              </div>
              <p className="text-xs text-[var(--color-text-muted)]">
                Use Google Authenticator, Authy, or any TOTP-compatible app to scan the code below.
              </p>
              {setupQuery.isLoading && (
                <p className="text-xs text-[var(--color-text-muted)]">Generating QR code…</p>
              )}
              {setupQuery.data && (
                <div className="flex flex-col items-center gap-3">
                  <img
                    src={setupQuery.data.qrCodeUri}
                    alt="MFA QR Code"
                    className="w-44 h-44 rounded-lg border-4 border-white"
                  />
                  <div className="text-center">
                    <p className="text-[10px] text-[var(--color-text-muted)] mb-1">
                      Can't scan? Enter this code manually:
                    </p>
                    <code className="text-xs font-mono bg-[var(--color-surface)] px-3 py-1.5 rounded-lg border border-[var(--color-border)] tracking-widest select-all">
                      {setupQuery.data.secret}
                    </code>
                  </div>
                </div>
              )}
            </div>

            <div className="space-y-2">
              <p className="text-xs font-semibold text-[var(--color-text)]">
                Step 2 — Enter the 6-digit code from your app to confirm
              </p>
              <div className="flex gap-3 items-end">
                <div className="w-48">
                  <Input
                    label=""
                    placeholder="000000"
                    value={totpCode}
                    onChange={e => setTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                    maxLength={6}
                  />
                </div>
                <Button
                  onClick={() => enableMutation.mutate()}
                  disabled={totpCode.length !== 6 || enableMutation.isPending}
                >
                  {enableMutation.isPending ? 'Verifying…' : 'Confirm & Enable'}
                </Button>
                <Button variant="ghost" onClick={handleCancel}>Cancel</Button>
              </div>
              {enableMutation.isError && (
                <p className="text-xs text-red-400">
                  Invalid code — make sure your app's time is synced and try again.
                </p>
              )}
            </div>
          </div>
        )}

        {/* Disable flow */}
        {mfaStep === 'confirm-disable' && (
          <div className="mt-4 space-y-3">
            <div className="rounded-lg bg-red-500/10 border border-red-500/30 px-4 py-3">
              <p className="text-xs font-semibold text-red-400 mb-1">Disabling two-factor authentication</p>
              <p className="text-xs text-[var(--color-text-muted)]">
                Enter the current 6-digit code from your authenticator app to confirm.
                Your account will be less secure without MFA.
              </p>
            </div>
            <div className="flex gap-3 items-end">
              <div className="w-48">
                <Input
                  label=""
                  placeholder="000000"
                  value={totpCode}
                  onChange={e => setTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  maxLength={6}
                />
              </div>
              <Button
                variant="ghost"
                onClick={() => disableMutation.mutate()}
                disabled={totpCode.length !== 6 || disableMutation.isPending}
              >
                {disableMutation.isPending ? 'Disabling…' : 'Confirm Disable'}
              </Button>
              <Button variant="secondary" onClick={handleCancel}>Cancel</Button>
            </div>
            {disableMutation.isError && (
              <p className="text-xs text-red-400">
                Invalid code — please try again.
              </p>
            )}
          </div>
        )}
      </Card>
    </div>
  )
}
