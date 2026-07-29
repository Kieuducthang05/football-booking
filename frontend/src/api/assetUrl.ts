import { apiClient } from './apiClient'

export function resolveApiAssetUrl(value: string) {
  if (/^https?:\/\//i.test(value) || value.startsWith('blob:') || value.startsWith('data:')) {
    return value
  }

  const baseUrl = apiClient.defaults.baseURL?.trim()
    || (typeof window !== 'undefined' ? window.location.origin : '')

  return baseUrl ? new URL(value, `${baseUrl.replace(/\/$/, '')}/`).toString() : value
}
