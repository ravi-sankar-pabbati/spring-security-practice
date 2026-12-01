import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { userManager } from '../auth/oidc'

/**
 * Compared to the first example, this file lost login/register/refresh/logout:
 * Keycloak does those. What's left is "attach the token, and renew it once on a 401".
 */
export const api = axios.create({ baseURL: '/api' })

export async function getAccessToken(): Promise<string | undefined> {
  const user = await userManager.getUser()
  return user && !user.expired ? user.access_token : undefined
}

// ---- Request interceptor: attach "Authorization: Bearer <token>" ----
api.interceptors.request.use(async (config) => {
  const token = await getAccessToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

/**
 * automaticSilentRenew normally renews before expiry. This catches the rest
 * (laptop was asleep, clock skew): renew once with the refresh token, then retry.
 * Several requests failing together share one renewal.
 */
let renewInFlight: Promise<unknown> | null = null

function renewOnce() {
  renewInFlight ??= userManager.signinSilent().finally(() => {
    renewInFlight = null
  })
  return renewInFlight
}

type RetryableConfig = InternalAxiosRequestConfig & { _retried?: boolean }

api.interceptors.response.use(
  (res) => res,
  async (error: AxiosError) => {
    const original = error.config as RetryableConfig | undefined
    if (error.response?.status === 401 && original && !original._retried && (await userManager.getUser())) {
      original._retried = true
      try {
        await renewOnce()
        return api(original) // the request interceptor adds the new token
      } catch {
        // Refresh token expired or the Keycloak session was ended: we're logged out
        await userManager.removeUser()
      }
    }
    return Promise.reject(error)
  },
)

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
