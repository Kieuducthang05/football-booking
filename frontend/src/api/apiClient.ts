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

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL?.trim() || undefined,
  timeout: 10_000,
  headers: {
    'Content-Type': 'application/json',
  },
})

apiClient.interceptors.request.use((config) => {
  const accessToken = getAccessToken()

  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }

  return config
})

apiClient.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    if (!axios.isAxiosError(error)) {
      return Promise.reject(normalizeApiError(error))
    }

    const request = error.config
    const canRefresh = error.response?.status === 401
      && request
      && !request.skipAuthRefresh
      && !request.authRetry

    if (canRefresh) {
      request.authRetry = true

      try {
        const accessToken = await refreshAccessTokenOnce()

        if (accessToken) {
          request.headers.Authorization = `Bearer ${accessToken}`
          return apiClient(request)
        }
      } catch {
        // The request below is rejected with its original normalized 401 error.
      }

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
  pendingRefresh ??= refreshAccessToken().finally(() => {
    pendingRefresh = null
  })
  return pendingRefresh
}
