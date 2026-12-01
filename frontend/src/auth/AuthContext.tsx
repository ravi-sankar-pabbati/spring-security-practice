import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import * as client from '../api/client'
import type { Role, Session } from '../api/types'

interface AuthState {
  session: Session | null
  /** true until we've tried to restore the session from the refresh cookie */
  loading: boolean
  hasRole: (role: Role) => boolean
  login: (username: string, password: string) => Promise<void>
  register: (username: string, password: string) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    client.onSessionChange(setSession)
    // Page reload wiped the in-memory access token. If the browser still holds a
    // valid refresh cookie, this quietly logs us back in.
    client
      .refreshSession()
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [])

  const value: AuthState = {
    session,
    loading,
    hasRole: (role) => session?.roles.includes(role) ?? false,
    login: client.login,
    register: client.register,
    logout: client.logout,
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
