import { createContext, useContext, useState, useCallback, type ReactNode } from 'react'
import { login as apiLogin, loginMfa as apiLoginMfa, logout as apiLogout } from '@/lib/queries'
import type { LoginRequest } from '@/types'
import type { QueryClient } from '@tanstack/react-query'

interface AuthState {
  accessToken: string | null
  username: string | null
  permissions: string[]
}

interface AuthCtx extends AuthState {
  login: (req: LoginRequest) => Promise<{ mfaRequired: boolean; userId: string | null }>
  loginMfa: (userId: string, code: string) => Promise<void>
  logout: () => Promise<void>
  hasPermission: (p: string) => boolean
}

const Ctx = createContext<AuthCtx | null>(null)

export function AuthProvider({ children, queryClient }: { children: ReactNode; queryClient: QueryClient }) {
  const [state, setState] = useState<AuthState>(() => ({
    accessToken: localStorage.getItem('access_token'),
    username: localStorage.getItem('username'),
    permissions: JSON.parse(localStorage.getItem('permissions') ?? '[]'),
  }))

  const login = useCallback(async (req: LoginRequest) => {
    const data = await apiLogin(req)
    if (!data.mfaRequired && data.accessToken) {
      localStorage.setItem('access_token', data.accessToken)
      if (data.refreshToken) localStorage.setItem('refresh_token', data.refreshToken)
      localStorage.setItem('username', req.username)
      setState({ accessToken: data.accessToken, username: req.username, permissions: [] })
      queryClient.clear()
    }
    return { mfaRequired: data.mfaRequired, userId: data.userId }
  }, [queryClient])

  const loginMfa = useCallback(async (userId: string, code: string) => {
    const data = await apiLoginMfa(userId, code)
    if (data.accessToken) {
      localStorage.setItem('access_token', data.accessToken)
      if (data.refreshToken) localStorage.setItem('refresh_token', data.refreshToken)
      setState(s => ({ ...s, accessToken: data.accessToken }))
      queryClient.clear()
    }
  }, [queryClient])

  const logout = useCallback(async () => {
    try { await apiLogout() } catch { /* ignore */ }
    localStorage.clear()
    setState({ accessToken: null, username: null, permissions: [] })
    queryClient.clear()
  }, [queryClient])

  const hasPermission = useCallback(
    (p: string) => state.permissions.includes(p),
    [state.permissions]
  )

  return (
    <Ctx.Provider value={{ ...state, login, loginMfa, logout, hasPermission }}>
      {children}
    </Ctx.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(Ctx)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
