import axios from 'axios'

import { normalizeApiError } from './apiError'

type AccessTokenProvider = () => string | null
type UnauthorizedHandler = () => void
type AccessTokenRefreshHandler = () => Promise<string | null>

const dispatchUnauthorizedEvent: UnauthorizedHandler = () => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('auth:unauthorized'))
  }
}

let getAccessToken: AccessTokenProvider = () => null
let handleUnauthorized: UnauthorizedHandler = dispatchUnauthorizedEvent
let refreshAccessToken: AccessTokenRefreshHandler = async () => null
let pendingRefresh: Promise<string | null> | null = null
let sessionGeneration = 0

export function getAuthSessionGeneration() {
  return sessionGeneration
}

// A token rotation keeps its generation; login/logout start a new identity boundary.
export function advanceAuthSession() {
  sessionGeneration += 1
  pendingRefresh = null
  return sessionGeneration
}

export function sessionChangedError() {
  return new axios.CanceledError('Phiên đăng nhập đã thay đổi. Vui lòng thử lại.')
}

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL?.trim() || undefined,
  timeout: 10_000,
  headers: {
    'Content-Type': 'application/json',
  },
})

apiClient.interceptors.request.use((config) => {
  config.authSessionGeneration ??= sessionGeneration
  if (config.authSessionGeneration !== sessionGeneration) throw sessionChangedError()
  const accessToken = getAccessToken()

  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  } else {
    config.headers.delete('Authorization')
  }

  return config
}, (error) => { throw error }, { synchronous: true })

apiClient.interceptors.response.use(
  (response) => {
    if (response.config.authSessionGeneration !== sessionGeneration) throw sessionChangedError()
    return response
  },
  async (error: unknown) => {
    if (axios.isCancel(error)) return Promise.reject(error)
    if (!axios.isAxiosError(error)) {
      return Promise.reject(normalizeApiError(error))
    }

    const request = error.config
    if (request && request.authSessionGeneration !== sessionGeneration) {
      return Promise.reject(sessionChangedError())
    }
    const canRefresh = error.response?.status === 401
      && request
      && !request.skipAuthRefresh
      && !request.authRetry

    if (canRefresh) {
      request.authRetry = true

      try {
        const accessToken = await refreshAccessTokenOnce()

        if (request.authSessionGeneration !== sessionGeneration) throw sessionChangedError()

        if (accessToken) {
          request.headers.Authorization = `Bearer ${accessToken}`
          return apiClient(request)
        }
      } catch {
        // The request below is rejected with its original normalized 401 error.
      }

      if (request.authSessionGeneration !== sessionGeneration) return Promise.reject(sessionChangedError())
      handleUnauthorized()
    } else if (error.response?.status === 401 && !request?.skipAuthRefresh) {
      handleUnauthorized()
    }

    return Promise.reject(normalizeApiError(error))
  },
)

export function setAccessTokenProvider(provider: AccessTokenProvider) {
  getAccessToken = provider
}

export function setUnauthorizedHandler(handler: UnauthorizedHandler) {
  handleUnauthorized = handler
}

export function setAccessTokenRefreshHandler(handler: AccessTokenRefreshHandler) {
  refreshAccessToken = handler
}

// HTTP retries and socket expiry must share one rotating refresh-token request.
export function refreshAccessTokenOnce(): Promise<string | null> {
  if (!pendingRefresh) {
    const generation = sessionGeneration
    const refresh = refreshAccessToken().then((token) => (
      generation === sessionGeneration ? token : null
    )).finally(() => {
      if (pendingRefresh === refresh) pendingRefresh = null
    })
    pendingRefresh = refresh
  }
  return pendingRefresh
}
