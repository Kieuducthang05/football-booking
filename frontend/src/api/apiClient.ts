import axios from 'axios'

import { normalizeApiError } from './apiError'

const ACCESS_TOKEN_KEY = 'accessToken'

type AccessTokenProvider = () => string | null
type UnauthorizedHandler = () => void

const readStoredAccessToken: AccessTokenProvider = () => {
  if (typeof window === 'undefined') {
    return null
  }

  return window.localStorage.getItem(ACCESS_TOKEN_KEY)
}

const dispatchUnauthorizedEvent: UnauthorizedHandler = () => {
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('auth:unauthorized'))
  }
}

let getAccessToken: AccessTokenProvider = readStoredAccessToken
let handleUnauthorized: UnauthorizedHandler = dispatchUnauthorizedEvent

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
  (error: unknown) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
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
