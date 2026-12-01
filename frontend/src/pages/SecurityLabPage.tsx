import axios from 'axios'
import { useEffect, useState } from 'react'
import { errorMessage, getAccessToken, refreshSession } from '../api/client'
import { useAuth } from '../auth/AuthContext'

/** A JWT is header.payload.signature - the payload is just base64url JSON. */
function decodePayload(token: string): Record<string, unknown> | null {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(part))
  } catch {
    return null
  }
}

type TokenMode = 'current' | 'none' | 'tampered'

interface Probe {
  label: string
  method: 'GET' | 'POST' | 'DELETE'
  path: string
  body?: unknown
  rule: string
}

const PROBES: Probe[] = [
  { label: 'List books', method: 'GET', path: '/api/books', rule: 'public' },
  { label: 'Who am I', method: 'GET', path: '/api/users/me', rule: 'authenticated' },
  { label: 'My orders', method: 'GET', path: '/api/orders/me', rule: 'USER' },
  { label: 'All orders', method: 'GET', path: '/api/orders', rule: 'ADMIN' },
  { label: 'Read order #1', method: 'GET', path: '/api/orders/1', rule: 'owner or ADMIN' },
  {
    label: 'Create book',
    method: 'POST',
    path: '/api/books',
    body: { title: 'Lab Book', author: 'Hacker', price: 1 },
    rule: 'ADMIN',
  },
]

interface Result {
  status: number | string
  body: string
}

export function SecurityLabPage() {
  const { session } = useAuth()
  const [mode, setMode] = useState<TokenMode>('current')
  const [results, setResults] = useState<Record<string, Result>>({})
  const [now, setNow] = useState(Date.now())

  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(t)
  }, [])

  const token = getAccessToken()
  const claims = token ? decodePayload(token) : null
  const secondsLeft = session ? Math.max(0, Math.round((Date.parse(session.expiresAt) - now) / 1000)) : 0

  function tokenFor(m: TokenMode) {
    if (m === 'none' || !token) return null
    if (m === 'tampered') {
      // Flip one character of the signature: payload still decodes fine, but verification fails
      const last = token.at(-1) === 'A' ? 'B' : 'A'
      return token.slice(0, -1) + last
    }
    return token
  }

  async function run(p: Probe) {
    const t = tokenFor(mode)
    try {
      // Plain axios (no interceptors) so we see the raw server answer - no auto-refresh
      const res = await axios.request({
        method: p.method,
        url: p.path,
        data: p.body,
        headers: t ? { Authorization: `Bearer ${t}` } : {},
      })
      setResults((r) => ({ ...r, [p.label]: { status: res.status, body: JSON.stringify(res.data).slice(0, 160) } }))
    } catch (err) {
      const status = axios.isAxiosError(err) ? (err.response?.status ?? 'ERR') : 'ERR'
      setResults((r) => ({ ...r, [p.label]: { status, body: errorMessage(err) } }))
    }
  }

  return (
    <>
      <h1>Security Lab 🧪</h1>
      <p className="muted">
        See what's inside your token and call each endpoint directly. The backend decides; the UI can't override it.
      </p>

      <div className="card">
        <h2>Your access token</h2>
        {token ? (
          <>
            <p>
              Expires in <strong>{Math.floor(secondsLeft / 60)}m {secondsLeft % 60}s</strong>{' '}
              <button className="secondary" onClick={() => refreshSession()}>Refresh now</button>
            </p>
            <pre className="token">{token}</pre>
            <h3>Decoded payload (anyone can read this, so it holds no secrets)</h3>
            <pre>{JSON.stringify(claims, null, 2)}</pre>
          </>
        ) : (
          <p className="muted">Not logged in, so no token. Calls below go out anonymously.</p>
        )}
      </div>

      <div className="card">
        <h2>Call the API</h2>
        <div className="modes">
          Send:
          {(['current', 'none', 'tampered'] as TokenMode[]).map((m) => (
            <label key={m}>
              <input type="radio" checked={mode === m} onChange={() => setMode(m)} />
              {m === 'current' ? 'my token' : m === 'none' ? 'no token' : 'tampered token'}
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
        <p className="muted">401 = who are you? (missing, invalid or expired token) · 403 = I know you, but no.</p>
      </div>
    </>
  )
}
