import { useAuth as useOidc } from 'react-oidc-context'
import { Link, Navigate } from 'react-router-dom'

/**
 * Keycloak redirects here with ?code=...&state=...
 * react-oidc-context sees the code and swaps it at Keycloak's token endpoint
 * (sending the PKCE code_verifier) for an access token, ID token and refresh token.
 */
export function CallbackPage() {
  const oidc = useOidc()

  if (oidc.error) {
    return (
      <div className="card narrow">
        <h1>Login failed</h1>
        <p className="error">{oidc.error.message}</p>
        <Link to="/">Back to books</Link>
      </div>
    )
  }
  if (oidc.isLoading || !oidc.user) return <p className="muted">Signing in…</p>

  const returnTo = (oidc.user.state as { returnTo?: string } | undefined)?.returnTo ?? '/'
  return <Navigate to={returnTo} replace />
}
