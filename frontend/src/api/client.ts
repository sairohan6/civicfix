import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'

export type Role = 'CITIZEN' | 'WORKER' | 'DEPT_ADMIN' | 'SUPER_ADMIN'

export interface User {
  id: number
  email: string
  fullName: string
  role: Role
  departmentId: number | null
}

export interface Session {
  accessToken: string
  expiresInSeconds: number
  user: User
}

/** For /auth endpoints, which use the cookie. It never sends the access token and never retries. */
export const authClient = axios.create({ baseURL: '/api/v1/auth' })

/** For everything else: sends the access token and renews it once when it has expired. */
export const api = axios.create({ baseURL: '/api/v1' })

// Memory only: a script injected into the page cannot find it in localStorage.
let accessToken: string | null = null
let onSessionEnded: () => void = () => {}

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function setSessionEndedHandler(handler: () => void) {
  onSessionEnded = handler
}

let pendingRefresh: Promise<Session> | null = null

/**
 * A refresh token works once, and reusing one signs the user out everywhere. So calls in this tab
 * share one request, and the browser lock makes other tabs wait and then send the new cookie.
 */
export function refreshSession(): Promise<Session> {
  pendingRefresh ??= withTabLock(async () => (await authClient.post<Session>('/refresh')).data)
    .then((session) => {
      setAccessToken(session.accessToken)
      return session
    })
    .finally(() => {
      pendingRefresh = null
    })
  return pendingRefresh
}

async function withTabLock<T>(work: () => Promise<T>): Promise<T> {
  // Web Locks exists only on secure origins, which includes localhost.
  if (!navigator.locks) return work()
  return await navigator.locks.request('civicfix-refresh', work)
}

api.interceptors.request.use((config) => {
  if (accessToken) config.headers.set('Authorization', `Bearer ${accessToken}`)
  return config
})

api.interceptors.response.use(undefined, async (error: AxiosError) => {
  const request = error.config as (InternalAxiosRequestConfig & { retried?: boolean }) | undefined
  if (error.response?.status !== 401 || !request || request.retried) throw error
  request.retried = true
  try {
    await refreshSession()
  } catch (refreshError) {
    // Only a rejected token ends the session. A network failure does not.
    if (axios.isAxiosError(refreshError) && refreshError.response?.status === 401) {
      setAccessToken(null)
      onSessionEnded()
    }
    throw error
  }
  return api(request)
})
