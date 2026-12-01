import { useEffect, type ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import type { Role } from '../api/types'
import { useAuth } from './AuthContext'

/**
 * UX only! This hides pages from people who can't use them, but anyone can
 * edit JavaScript in their browser. The REAL protection is on the backend.
 */
export function ProtectedRoute({ role, children }: { role?: Role; children: ReactNode }) {
  const { session, loading, hasRole, login } = useAuth()
  const location = useLocation()

  useEffect(() => {
    // Not logged in: go to Keycloak, and come back here afterwards
    if (!loading && !session) void login(location.pathname)
  }, [loading, session, login, location.pathname])

  if (loading || !session) return <p className="muted">Checking session…</p>
  if (role && !hasRole(role)) return <Navigate to="/forbidden" replace />
  return <>{children}</>
}
