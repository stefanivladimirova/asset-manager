import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { Server, Eye, EyeOff } from 'lucide-react'
import { useAuth } from '@/context/AuthContext'
import { Input } from '@/components/ui/Input'
import { Button } from '@/components/ui/Button'

export default function LoginPage() {
  const { login, loginMfa } = useAuth()
  const navigate = useNavigate()

  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPass, setShowPass] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  // MFA step
  const [mfaStep, setMfaStep] = useState(false)
  const [mfaUserId, setMfaUserId] = useState<string | null>(null)
  const [totpCode, setTotpCode] = useState('')

  const handleLogin = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const { mfaRequired, userId } = await login({ username, password })
      if (mfaRequired) {
        setMfaStep(true)
        setMfaUserId(userId)
      } else {
        navigate('/dashboard')
      }
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
      setError(msg ?? 'Invalid credentials')
    } finally {
      setLoading(false)
    }
  }

  const handleMfa = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      await loginMfa(mfaUserId!, totpCode)
      navigate('/dashboard')
    } catch {
      setError('Invalid TOTP code')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-screen bg-[var(--color-bg)] flex items-center justify-center p-4">
      <div className="w-full max-w-sm">
        {/* Logo */}
        <div className="flex flex-col items-center mb-8">
          <div className="w-12 h-12 rounded-2xl bg-[var(--color-primary)] flex items-center justify-center mb-4 shadow-lg shadow-indigo-500/20">
            <Server size={22} className="text-white" />
          </div>
          <h1 className="text-xl font-bold text-[var(--color-text)]">AssetManager</h1>
          <p className="text-sm text-[var(--color-text-muted)] mt-1">IT Infrastructure Platform</p>
        </div>

        {/* Card */}
        <div className="rounded-2xl border border-[var(--color-border)] bg-[var(--color-surface)] p-7">
          {!mfaStep ? (
            <>
              <h2 className="text-base font-semibold text-[var(--color-text)] mb-5">Sign in</h2>
              <form onSubmit={handleLogin} className="space-y-4">
                <Input
                  id="username"
                  label="Username"
                  type="text"
                  autoComplete="username"
                  value={username}
                  onChange={e => setUsername(e.target.value)}
                  placeholder="admin"
                  required
                />
                <div className="relative">
                  <Input
                    id="password"
                    label="Password"
                    type={showPass ? 'text' : 'password'}
                    autoComplete="current-password"
                    value={password}
                    onChange={e => setPassword(e.target.value)}
                    placeholder="••••••••"
                    required
                  />
                  <button
                    type="button"
                    onClick={() => setShowPass(s => !s)}
                    className="absolute right-3 top-7 text-[var(--color-text-muted)] hover:text-[var(--color-text)]"
                  >
                    {showPass ? <EyeOff size={15} /> : <Eye size={15} />}
                  </button>
                </div>
                {error && (
                  <p className="text-xs text-red-400 bg-red-900/20 border border-red-800 rounded-lg px-3 py-2">
                    {error}
                  </p>
                )}
                <Button type="submit" className="w-full justify-center" disabled={loading} size="lg">
                  {loading ? 'Signing in…' : 'Sign in'}
                </Button>
              </form>
            </>
          ) : (
            <>
              <div className="mb-5">
                <h2 className="text-base font-semibold text-[var(--color-text)]">Two-factor authentication</h2>
                <p className="text-xs text-[var(--color-text-muted)] mt-1">
                  Enter the 6-digit code from your authenticator app
                </p>
              </div>
              <form onSubmit={handleMfa} className="space-y-4">
                <Input
                  id="totp"
                  label="Authenticator code"
                  type="text"
                  inputMode="numeric"
                  pattern="\d{6}"
                  maxLength={6}
                  value={totpCode}
                  onChange={e => setTotpCode(e.target.value)}
                  placeholder="000000"
                  required
                  autoFocus
                />
                {error && (
                  <p className="text-xs text-red-400 bg-red-900/20 border border-red-800 rounded-lg px-3 py-2">
                    {error}
                  </p>
                )}
                <Button type="submit" className="w-full justify-center" disabled={loading} size="lg">
                  {loading ? 'Verifying…' : 'Verify'}
                </Button>
                <button
                  type="button"
                  onClick={() => { setMfaStep(false); setError('') }}
                  className="w-full text-xs text-[var(--color-text-muted)] hover:text-[var(--color-text)] mt-1"
                >
                  ← Back
                </button>
              </form>
            </>
          )}
        </div>

        <p className="text-center text-xs text-[var(--color-text-muted)] mt-6">
          Default credentials: admin / Admin123!
        </p>
      </div>
    </div>
  )
}
