import axios, { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  advanceAuthSession, apiClient, refreshAccessTokenOnce,
  setAccessTokenProvider, setAccessTokenRefreshHandler, setUnauthorizedHandler,
} from './apiClient'

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: Error) => void
  const promise = new Promise<T>((done, fail) => { resolve = done; reject = fail })
  return { promise, resolve, reject }
}
function response(config: InternalAxiosRequestConfig, status = 200, data: unknown = 'private-data'): AxiosResponse {
  return { config, status, data, statusText: String(status), headers: {} }
}
function unauthorized(config: InternalAxiosRequestConfig) {
  return new AxiosError('Unauthorized', 'ERR_BAD_REQUEST', config, undefined, response(config, 401))
}

const originalAdapter = apiClient.defaults.adapter
let token: string | null
const unauthorizedHandler = vi.fn()

beforeEach(() => {
  advanceAuthSession()
  token = 'account-a-token'
  setAccessTokenProvider(() => token)
  setUnauthorizedHandler(unauthorizedHandler)
  unauthorizedHandler.mockClear()
})
afterEach(() => {
  advanceAuthSession()
  apiClient.defaults.adapter = originalAdapter
  setAccessTokenProvider(() => null)
  setAccessTokenRefreshHandler(async () => null)
  setUnauthorizedHandler(() => undefined)
})

describe('HTTP identity boundaries', () => {
  it.each([200, 401, 403])('rejects a delayed %i from the old session without refreshing or logging out the new user', async (status) => {
    const result = deferred<AxiosResponse>()
    let sent!: InternalAxiosRequestConfig
    apiClient.defaults.adapter = (config) => { sent = config; return result.promise }
    const refresh = vi.fn().mockResolvedValue('unexpected-token')
    setAccessTokenRefreshHandler(refresh)
    const pending = apiClient.get('/api/private')
    const rejected = expect(pending).rejects.toSatisfy(axios.isCancel)
    expect(sent.headers.Authorization).toBe('Bearer account-a-token')
    advanceAuthSession()
    token = 'account-b-token'
    if (status === 200) result.resolve(response(sent))
    else result.reject(new AxiosError('Rejected', 'ERR_BAD_REQUEST', sent, undefined, response(sent, status)))
    await rejected
    expect(refresh).not.toHaveBeenCalled()
    expect(unauthorizedHandler).not.toHaveBeenCalled()
  })

  it('does not replay an old write using the next account token after a pending refresh', async () => {
    const refreshed = deferred<string | null>()
    const refresh = vi.fn().mockReturnValue(refreshed.promise)
    setAccessTokenRefreshHandler(refresh)
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => { throw unauthorized(config) })
    apiClient.defaults.adapter = adapter
    const pending = apiClient.post('/api/bookings', { stadiumId: 1 })
    const rejected = expect(pending).rejects.toSatisfy(axios.isCancel)
    await vi.waitFor(() => expect(refresh).toHaveBeenCalledOnce())
    advanceAuthSession()
    token = 'account-b-token'
    refreshed.resolve('account-a-new-token')
    await rejected
    expect(adapter).toHaveBeenCalledOnce()
    expect(unauthorizedHandler).not.toHaveBeenCalled()
  })

  it('retries a 401 with the rotated token inside the same session', async () => {
    setAccessTokenRefreshHandler(async () => { token = 'rotated-a'; return token })
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
      if (!config.authRetry) throw unauthorized(config)
      expect(config.headers.Authorization).toBe('Bearer rotated-a')
      return response(config, 200, 'allowed')
    })
    apiClient.defaults.adapter = adapter
    expect((await apiClient.get('/api/private')).data).toBe('allowed')
    expect(adapter).toHaveBeenCalledTimes(2)
    expect(unauthorizedHandler).not.toHaveBeenCalled()
  })

  it('rejects an explicit retry across sessions before dispatching it', async () => {
    let saved!: InternalAxiosRequestConfig
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => { saved = config; return response(config) })
    apiClient.defaults.adapter = adapter
    await apiClient.get('/api/private')
    advanceAuthSession()
    token = 'account-b-token'
    await expect(apiClient(saved)).rejects.toSatisfy(axios.isCancel)
    expect(adapter).toHaveBeenCalledOnce()
  })

  it('does not reuse or clear the new session refresh promise when the old one completes', async () => {
    const oldRefresh = deferred<string | null>()
    const newRefresh = deferred<string | null>()
    const handler = vi.fn().mockReturnValueOnce(oldRefresh.promise).mockReturnValueOnce(newRefresh.promise)
    setAccessTokenRefreshHandler(handler)
    const oldPending = refreshAccessTokenOnce()
    advanceAuthSession()
    const newPending = refreshAccessTokenOnce()
    oldRefresh.resolve('old-token')
    expect(await oldPending).toBeNull()
    expect(refreshAccessTokenOnce()).toBe(newPending)
    expect(handler).toHaveBeenCalledTimes(2)
    newRefresh.resolve('new-token')
    expect(await newPending).toBe('new-token')
  })

  it('removes a leftover Authorization header after local logout', async () => {
    token = null
    apiClient.defaults.adapter = async (config) => {
      expect(config.headers.has('Authorization')).toBe(false)
      return response(config)
    }
    await apiClient.get('/api/public', { headers: { Authorization: 'Bearer old-token' } })
  })
})
