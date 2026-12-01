import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import type { Session, TokenResponse } from './types'

/**
 * The access token lives ONLY in this module's memory:
 *  - not in localStorage  -> an XSS script can't just read it from storage
 *  - lost on page reload   -> we silently get a new one via the HttpOnly refresh cookie
 */
let accessToken: string | null = null

type SessionListener = (session: Session | null) => void
let sessionListener: SessionListener | null = null

export function onSessionChange(listener: SessionListener) {
  sessionListener = listener
}

export function getAccessToken() {
  return accessToken
}

function applyTokens(data: TokenResponse | null) {
  accessToken = data?.accessToken ?? null
  sessionListener?.(
    data ? { username: data.username, roles: data.roles, expiresAt: data.expiresAt } : null,
  )
}

export const api = axios.create({
  baseURL: '/api',
  withCredentials: true, // send the refresh cookie (only matters cross-origin)
})

// ---- Request interceptor: attach "Authorization: Bearer <token>" ----
api.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

/**
 * Refresh tokens are single-use (rotation). If two requests hit 401 at the same
 * time and BOTH tried to refresh, the second would reuse a spent token and the
 * server would revoke the whole session. So all callers share one in-flight refresh.
 */
let refreshInFlight: Promise<TokenResponse> | null = null

export function refreshSession(): Promise<TokenResponse> {
  if (!refreshInFlight) {
    refreshInFlight = axios
      .post<TokenResponse>('/api/auth/refresh', null, { withCredentials: true })
      .then((res) => {
        applyTokens(res.data)
        return res.data
      })
      .catch((err) => {
        applyTokens(null)
        throw err
      })
      .finally(() => {
        refreshInFlight = null
      })
  }
  return refreshInFlight
}

// ---- Response interceptor: on 401, refresh once and retry the original request ----
type RetryableConfig = InternalAxiosRequestConfig & { _retried?: boolean }

api.interceptors.response.use(
  (res) => res,
  async (error: AxiosError) => {
    const original = error.config as RetryableConfig | undefined
    const isAuthCall = original?.url?.startsWith('/auth/')

    if (error.response?.status === 401 && original && !original._retried && !isAuthCall) {
      original._retried = true
      try {
        await refreshSession()
        original.headers.Authorization = `Bearer ${accessToken}`
        return api(original)
      } catch {
        // refresh failed -> session is over; fall through and reject
      }
    }
    return Promise.reject(error)
  },
)

// ---- Auth endpoints ----
export async function login(username: string, password: string) {
  const res = await api.post<TokenResponse>('/auth/login', { username, password })
  applyTokens(res.data)
}

export async function register(username: string, password: string) {
  const res = await api.post<TokenResponse>('/auth/register', { username, password })
  applyTokens(res.data)
}

export async function logout() {
  try {
    await api.post('/auth/logout')
  } finally {
    applyTokens(null)
  }
}

/** Turns Spring's ProblemDetail JSON into a readable message. */
export function errorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { detail?: string } | undefined
    if (data?.detail) return `${err.response?.status}: ${data.detail}`
    if (err.response) return `${err.response.status} ${err.response.statusText}`
    return err.message
  }
  return String(err)
}
