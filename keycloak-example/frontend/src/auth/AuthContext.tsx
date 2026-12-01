import { createContext, useContext, type ReactNode } from 'react'
import { AuthProvider as OidcProvider, useAuth as useOidc } from 'react-oidc-context'
import type { Role, Session } from '../api/types'
import { decodeJwt, onSigninCallback, userManager } from './oidc'

interface AuthState {
  session: Session | null
  /** true while restoring the session from storage or finishing a login redirect */
  loading: boolean
  hasRole: (role: Role) => boolean
  /** Redirects to Keycloak's login page. returnTo = where to land afterwards. */
  login: (returnTo?: string) => Promise<void>
  /** Redirects to Keycloak's registration page (OIDC prompt=create). */
  register: () => Promise<void>
  /** Ends the Keycloak SSO session too, not just this app's copy of the tokens. */
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

const APP_ROLES: Role[] = ['USER', 'ADMIN']

/**
 * Keeps the same useAuth() shape as the first example so the pages barely change.
 * Underneath, react-oidc-context + oidc-client-ts do the OpenID Connect work.
 */
function AuthBridge({ children }: { children: ReactNode }) {
  const oidc = useOidc()
  const user = oidc.user

  let session: Session | null = null
  if (user && !user.expired) {
    // UX only: we peek into the access token to show/hide menu items. The API never
    // trusts the browser's opinion; it checks the token's signature and roles itself.
    const claims = decodeJwt(user.access_token) as { realm_access?: { roles?: string[] } } | null
    const roles = (claims?.realm_access?.roles ?? []).filter((r): r is Role => APP_ROLES.includes(r as Role))
    session = {
      sub: user.profile.sub,
      username: user.profile.preferred_username ?? user.profile.sub,
      roles,
      expiresAt: new Date((user.expires_at ?? 0) * 1000).toISOString(),
    }
  }

  const value: AuthState = {
    session,
    loading: oidc.isLoading,
    hasRole: (role) => session?.roles.includes(role) ?? false,
    login: (returnTo = '/') => oidc.signinRedirect({ state: { returnTo } }),
    register: () => oidc.signinRedirect({ prompt: 'create', state: { returnTo: '/' } }),
    logout: () => oidc.signoutRedirect(),
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function AuthProvider({ children }: { children: ReactNode }) {
  return (
    <OidcProvider userManager={userManager} onSigninCallback={onSigninCallback}>
      <AuthBridge>{children}</AuthBridge>
    </OidcProvider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
