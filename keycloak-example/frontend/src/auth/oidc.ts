import { UserManager, WebStorageStateStore } from 'oidc-client-ts'

export const KEYCLOAK_URL = 'http://localhost:8180'
export const REALM_URL = `${KEYCLOAK_URL}/realms/bookstore`

/**
 * One UserManager for the whole app. React components reach it through react-oidc-context;
 * the Axios client (outside React) imports it directly.
 */
export const userManager = new UserManager({
  // oidc-client-ts reads <authority>/.well-known/openid-configuration to find the
  // authorize, token, userinfo and logout URLs. Same discovery document Spring Boot uses.
  authority: REALM_URL,
  client_id: 'bookstore-spa', // public client: no secret, PKCE instead
  redirect_uri: `${window.location.origin}/callback`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  // Authorization Code flow. The library creates the PKCE code_verifier / code_challenge (S256).
  response_type: 'code',
  scope: 'openid profile email',
  // ~60s before the access token expires, use the refresh token to get a new one.
  automaticSilentRenew: true,
  // Tokens survive a page reload, but any script on this origin (XSS) can read them.
  // The first example kept the access token in memory and the refresh token in an
  // HttpOnly cookie instead. See README, exercise 6 (BFF) for the trade-off.
  userStore: new WebStorageStateStore({ store: window.sessionStorage }),
})

/** Removes ?code=...&state=... from the address bar after the login redirect. */
export function onSigninCallback() {
  window.history.replaceState({}, document.title, window.location.pathname)
}

/** A JWT is header.payload.signature - the payload is just base64url JSON. */
export function decodeJwt(token: string | undefined): Record<string, unknown> | null {
  if (!token) return null
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(part))
  } catch {
    return null
  }
}
