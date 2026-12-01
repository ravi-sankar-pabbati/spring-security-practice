import axios from 'axios'
import { useEffect, useState } from 'react'
import { useAuth as useOidc } from 'react-oidc-context'
import { errorMessage } from '../api/client'
import { decodeJwt } from '../auth/oidc'

type TokenMode = 'access' | 'none' | 'tampered' | 'id'

const MODES: Record<TokenMode, string> = {
  access: 'my access token',
  none: 'no token',
  tampered: 'tampered access token',
  id: 'my ID token (wrong audience)',
}

interface Probe {
  label: string
  method: 'GET' | 'POST'
  path: string
  body?: unknown
  rule: string
}

const PROBES: Probe[] = [
  { label: 'List books', method: 'GET', path: '/api/books', rule: 'public' },
  { label: 'Who am I', method: 'GET', path: '/api/me', rule: 'authenticated' },
  { label: 'My orders', method: 'GET', path: '/api/orders/me', rule: 'USER' },
  { label: 'All orders', method: 'GET', path: '/api/orders', rule: 'ADMIN' },
  { label: 'Read order #1', method: 'GET', path: '/api/orders/1', rule: 'owner (admin) or ADMIN' },
  { label: 'Read order #2', method: 'GET', path: '/api/orders/2', rule: 'owner (user) or ADMIN' },
  {
    label: 'Create book',
    method: 'POST',
    path: '/api/books',
    body: { title: 'Lab Book', author: 'Hacker', price: 1 },
    rule: 'ADMIN',
  },
]

/** What each Keycloak claim means. Claims not listed here are shown without a note. */
const CLAIM_NOTES: Record<string, string> = {
  iss: 'Issuer. Must equal issuer-uri in application.yml exactly, port included.',
  aud: 'Audience: who the token is for. The API requires "bookstore-api".',
  azp: 'Authorized party: the client that asked for this token.',
  sub: "Keycloak's user id. Orders are owned by this, not by the username.",
  preferred_username: 'Display name only. Can be changed in Keycloak.',
  realm_access: 'Realm roles. The API keeps only USER and ADMIN.',
  scope: 'What the client asked for at login.',
  sid: 'Keycloak SSO session id. Logout ends this session.',
  exp: 'Expiry (seconds since 1970).',
  typ: '"Bearer" for access tokens, "ID" for ID tokens.',
}

const SHOWN_CLAIMS = ['iss', 'aud', 'azp', 'typ', 'sub', 'preferred_username', 'realm_access', 'scope', 'sid', 'exp']

function ClaimsTable({ claims }: { claims: Record<string, unknown> }) {
  return (
    <table className="claims">
      <tbody>
        {SHOWN_CLAIMS.filter((c) => c in claims).map((c) => (
          <tr key={c}>
            <td>{c}</td>
            <td className="val">{JSON.stringify(claims[c])}</td>
            <td className="muted">{CLAIM_NOTES[c]}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

interface Result {
  status: number | string
  body: string
}

export function SecurityLabPage() {
  const oidc = useOidc()
  const [mode, setMode] = useState<TokenMode>('access')
  const [results, setResults] = useState<Record<string, Result>>({})
  const [now, setNow] = useState(Date.now())
  const [renewError, setRenewError] = useState('')

  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(t)
  }, [])

  const user = oidc.user
  const accessToken = user?.access_token
  const idToken = user?.id_token
  const access = decodeJwt(accessToken)
  const id = decodeJwt(idToken)
  const secondsLeft = user?.expires_at ? Math.max(0, user.expires_at - Math.floor(now / 1000)) : 0

  function tokenFor(m: TokenMode) {
    if (m === 'none' || !accessToken) return null
    if (m === 'id') return idToken ?? null
    if (m === 'tampered') {
      // Flip one character of the signature: payload still decodes fine, but verification fails
      const last = accessToken.at(-1) === 'A' ? 'B' : 'A'
      return accessToken.slice(0, -1) + last
    }
    return accessToken
  }

  async function renew() {
    setRenewError('')
    try {
      await oidc.signinSilent() // refresh_token grant at Keycloak's token endpoint
    } catch (e) {
      setRenewError(errorMessage(e))
    }
  }

  async function run(p: Probe) {
    const t = tokenFor(mode)
    try {
      // Plain axios (no interceptors) so we see the raw server answer - no auto-renew
      const res = await axios.request({
        method: p.method,
        url: p.path,
        data: p.body,
        headers: t ? { Authorization: `Bearer ${t}` } : {},
      })
      setResults((r) => ({ ...r, [p.label]: { status: res.status, body: JSON.stringify(res.data).slice(0, 200) } }))
    } catch (err) {
      const status = axios.isAxiosError(err) ? (err.response?.status ?? 'ERR') : 'ERR'
      setResults((r) => ({ ...r, [p.label]: { status, body: errorMessage(err) } }))
    }
  }

  return (
    <>
      <h1>Security Lab 🧪</h1>
      <p className="muted">
        Keycloak issued these tokens; Spring Boot only checks them. Call each endpoint directly and see what the backend decides.
      </p>

      {access ? (
        <div className="card">
          <h2>Access token: for the API</h2>
          <p>
            Expires in <strong>{Math.floor(secondsLeft / 60)}m {secondsLeft % 60}s</strong>{' '}
            <button className="secondary" onClick={renew}>Renew now</button>{' '}
            <span className="muted">(automatic about a minute before expiry)</span>
          </p>
          {renewError && <p className="error">{renewError}</p>}
          <ClaimsTable claims={access} />
          <details>
            <summary className="muted">Raw token and full payload</summary>
            <pre className="token">{accessToken}</pre>
            <pre>{JSON.stringify(access, null, 2)}</pre>
          </details>
        </div>
      ) : (
        <div className="card">
          <p className="muted">Not logged in, so no token. Calls below go out anonymously.</p>
        </div>
      )}

      {id && (
        <div className="card">
          <h2>ID token: for this app only</h2>
          <p className="muted">
            Tells the React app <em>who</em> logged in. Its <code>aud</code> is the SPA, not the API, so the API must refuse it.
            Logout sends it back to Keycloak as <code>id_token_hint</code>.
          </p>
          <ClaimsTable claims={id} />
        </div>
      )}

      <div className="card">
        <h2>Call the API</h2>
        <div className="modes">
          Send:
          {(Object.keys(MODES) as TokenMode[]).map((m) => (
            <label key={m}>
              <input type="radio" checked={mode === m} onChange={() => setMode(m)} />
              {MODES[m]}
            </label>
          ))}
        </div>
        <table>
          <thead><tr><th>Endpoint</th><th>Rule</th><th></th><th>Status</th><th>Response</th></tr></thead>
          <tbody>
            {PROBES.map((p) => {
              const r = results[p.label]
              const cls = r ? (Number(r.status) < 300 ? 'ok' : Number(r.status) === 401 ? 'warn' : 'bad') : ''
              return (
                <tr key={p.label}>
                  <td><code>{p.method} {p.path}</code></td>
                  <td>{p.rule}</td>
                  <td><button onClick={() => run(p)}>Call</button></td>
                  <td><span className={`status ${cls}`}>{r?.status ?? '-'}</span></td>
                  <td className="resp">{r?.body}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
        <p className="muted">401 = who are you? (missing, invalid, expired or not-for-this-API token) · 403 = I know you, but no.</p>
      </div>
    </>
  )
}
