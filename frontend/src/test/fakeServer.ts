import { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { api, authClient, type Session } from '../api/client'

type Handler = (config: InternalAxiosRequestConfig) => { status: number; data?: unknown }

/** Replaces the network layer only, so interceptors and error handling run for real. */
export function fakeServer(handlers: Record<string, Handler>) {
  const calls: string[] = []
  const adapter = async (config: InternalAxiosRequestConfig): Promise<AxiosResponse> => {
    const path = config.url ?? ''
    calls.push(path)
    await Promise.resolve()
    const { status, data } = handlers[path]?.(config) ?? { status: 404 }
    const response = { status, data, statusText: '', headers: {}, config } as AxiosResponse
    if (status >= 400) throw new AxiosError('failed', undefined, config, null, response)
    return response
  }
  api.defaults.adapter = adapter
  authClient.defaults.adapter = adapter
  return calls
}

export function sessionFor(accessToken: string): Session {
  return {
    accessToken,
    expiresInSeconds: 900,
    user: { id: 1, email: 'asha@example.com', fullName: 'Asha', role: 'CITIZEN', departmentId: null },
  }
}
