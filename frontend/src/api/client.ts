import axios, { type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '../store/useAuthStore'
import type { AuthSession } from '../types/auth.types'
import { ApiError, type ProblemDetail } from '../types/problemDetail.types'

declare module 'axios' {
  interface AxiosRequestConfig {
    skipSession?: boolean
    idempotencyKey?: string
    retriedAfterRefresh?: boolean
    sessionUserId?: string
  }
}

export const api = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL?.trim() || undefined, timeout: 15_000 })
const refreshApi = axios.create({ baseURL: api.defaults.baseURL, timeout: 15_000 })
let refreshing: { token: string; promise: Promise<string> } | undefined

function trace(config: InternalAxiosRequestConfig) {
  config.headers.set('X-Correlation-Id', crypto.randomUUID())
  return config
}

refreshApi.interceptors.request.use(trace)
api.interceptors.request.use(config => {
  trace(config)
  const session = useAuthStore.getState().session
  if (session && !config.skipSession) {
    config.sessionUserId = session.user.id
    config.headers.set('Authorization', `Bearer ${session.accessToken}`)
  }
  if (config.idempotencyKey) config.headers.set('Idempotency-Key', config.idempotencyKey)
  return config
})

function normalize(error: unknown): ApiError {
  if (!axios.isAxiosError<ProblemDetail>(error)) return new ApiError(0, 'The request could not be completed.')
  const detail = typeof error.response?.data === 'object' ? error.response.data : undefined
  const status = error.response?.status ?? 0
  const message = detail?.detail ?? detail?.title ?? (status ? `The request failed (${status}).` : 'Could not reach the server. Try again.')
  const traceId = detail?.correlationId ?? error.response?.headers['x-correlation-id']
  return new ApiError(status, message, typeof traceId === 'string' ? traceId : undefined)
}

function refresh(refreshToken: string) {
  if (refreshing?.token === refreshToken) return refreshing.promise
  const promise = refreshApi.post<AuthSession>('/api/auth/refresh', { refreshToken }).then(({ data }) => {
    if (useAuthStore.getState().session?.refreshToken !== refreshToken) throw new ApiError(401, 'The session changed.')
    useAuthStore.getState().setSession(data)
    return data.accessToken
  }).catch(error => {
    if (useAuthStore.getState().session?.refreshToken === refreshToken) useAuthStore.getState().setSession(null)
    throw error
  }).finally(() => {
    if (refreshing?.promise === promise) refreshing = undefined
  })
  refreshing = { token: refreshToken, promise }
  return promise
}

api.interceptors.response.use(response => {
  if (String(response.headers['content-type']).includes('text/html')) {
    throw new ApiError(502, 'The API returned a web page. Check the gateway or development proxy settings.')
  }
  return response
}, async (error: unknown) => {
  if (axios.isCancel(error)) throw error
  if (axios.isAxiosError(error)) {
    const config = error.config
    const session = useAuthStore.getState().session
    const sent = config?.headers.get('Authorization')
    if (error.response?.status === 401 && config && !config.skipSession && !config.retriedAfterRefresh && session && config.sessionUserId === session.user.id && sent) {
      config.retriedAfterRefresh = true
      try {
        if (sent === `Bearer ${session.accessToken}`) await refresh(session.refreshToken)
        if (useAuthStore.getState().session?.user.id !== session.user.id) throw new ApiError(401, 'The session changed.')
      } catch {
        throw new ApiError(401, 'Your session expired. Sign in again.')
      }
      return api.request(config)
    }
  }
  throw normalize(error)
})
